package com.ward.hospital.service;

import com.ward.hospital.domain.Role;
import com.ward.hospital.domain.SupportAttachment;
import com.ward.hospital.domain.SupportAttachmentContent;
import com.ward.hospital.domain.SupportMessage;
import com.ward.hospital.domain.SupportNotificationType;
import com.ward.hospital.domain.SupportTicket;
import com.ward.hospital.domain.SupportTicketStatus;
import com.ward.hospital.domain.User;
import com.ward.hospital.dto.support.SupportAttachmentDownload;
import com.ward.hospital.dto.support.SupportMessageRequest;
import com.ward.hospital.dto.support.SupportTicketCreateRequest;
import com.ward.hospital.dto.support.SupportTicketDecisionRequest;
import com.ward.hospital.dto.support.SupportTicketResponse;
import com.ward.hospital.dto.support.SupportTicketSummaryResponse;
import com.ward.hospital.exception.BusinessRuleException;
import com.ward.hospital.exception.ForbiddenOperationException;
import com.ward.hospital.exception.NotFoundException;
import com.ward.hospital.repository.SupportAttachmentContentRepository;
import com.ward.hospital.repository.SupportAttachmentRepository;
import com.ward.hospital.repository.SupportMessageRepository;
import com.ward.hospital.repository.SupportTicketRepository;
import com.ward.hospital.repository.UserRepository;
import com.ward.hospital.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class SupportService {

    private static final long MAX_ATTACHMENT_SIZE = 5L * 1024 * 1024;
    private static final int MAX_ATTACHMENTS = 5;
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a
    };

    private final SupportTicketRepository ticketRepository;
    private final SupportMessageRepository messageRepository;
    private final SupportAttachmentRepository attachmentRepository;
    private final SupportAttachmentContentRepository attachmentContentRepository;
    private final UserRepository userRepository;
    private final SupportNotificationService notificationService;

    public SupportService(SupportTicketRepository ticketRepository,
                          SupportMessageRepository messageRepository,
                          SupportAttachmentRepository attachmentRepository,
                          SupportAttachmentContentRepository attachmentContentRepository,
                          UserRepository userRepository,
                          SupportNotificationService notificationService) {
        this.ticketRepository = ticketRepository;
        this.messageRepository = messageRepository;
        this.attachmentRepository = attachmentRepository;
        this.attachmentContentRepository = attachmentContentRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    public List<SupportTicketSummaryResponse> findTickets(UserPrincipal actor) {
        List<SupportTicket> tickets = actor.isAdmin()
                ? ticketRepository.findAllByOrderByLastMessageAtDesc()
                : ticketRepository.findByOwnerIdOrderByLastMessageAtDesc(actor.getId());
        return tickets.stream()
                .map(ticket -> SupportTicketSummaryResponse.from(
                        ticket, messageRepository.countByTicketId(ticket.getId())))
                .toList();
    }

    public SupportTicketResponse findTicket(Long id, UserPrincipal actor) {
        return SupportTicketResponse.from(requireVisibleTicket(id, actor));
    }

    @Transactional
    public void deleteTicket(Long id, UserPrincipal actor) {
        requireTicketVisibility(id, actor);
        notificationService.deleteForTicket(id);
        attachmentContentRepository.deleteAllByTicketId(id);
        attachmentRepository.deleteAllByTicketId(id);
        messageRepository.deleteAllByTicketId(id);
        ticketRepository.deleteById(id);
    }

    @Transactional
    public SupportTicketResponse createTicket(SupportTicketCreateRequest request,
                                              List<MultipartFile> files,
                                              UserPrincipal actor) {
        if (actor.getRole() == Role.ADMIN) {
            throw new ForbiddenOperationException("Администратор может отвечать на обращения, но не создавать их");
        }
        List<AttachmentData> attachments = readAttachments(files);
        User owner = findUser(actor.getId());
        LocalDateTime now = LocalDateTime.now();
        SupportTicket ticket = ticketRepository.save(new SupportTicket(owner, request.subject().trim(), now));
        SupportMessage message = new SupportMessage(ticket, owner, request.message().trim());
        ticket.addMessage(message);
        messageRepository.save(message);
        for (AttachmentData attachment : attachments) {
            SupportAttachment entity = new SupportAttachment(
                    message, attachment.fileName(), attachment.contentType(), attachment.content().length);
            message.addAttachment(entity);
            SupportAttachment saved = attachmentRepository.save(entity);
            attachmentContentRepository.save(new SupportAttachmentContent(saved, attachment.content()));
        }
        notificationService.notifyAdministrators(ticket, SupportNotificationType.NEW_SUPPORT_TICKET,
                owner.getFullName());
        return SupportTicketResponse.from(ticketRepository.findDetailedById(ticket.getId())
                .orElseThrow(() -> new NotFoundException("Обращение не найдено")));
    }

    public SupportAttachmentDownload downloadAttachment(Long ticketId,
                                                        Long messageId,
                                                        Long attachmentId,
                                                        UserPrincipal actor) {
        requireTicketVisibility(ticketId, actor);
        SupportAttachmentContent attachmentContent = attachmentContentRepository
                .findDetailed(ticketId, messageId, attachmentId)
                .orElseThrow(() -> new NotFoundException("Прикреплённый файл не найден"));
        SupportAttachment attachment = attachmentContent.getAttachment();
        return new SupportAttachmentDownload(
                attachment.getFileName(),
                attachment.getContentType(),
                attachmentContent.getContent()
        );
    }

    @Transactional
    public SupportTicketResponse addMessage(Long ticketId, SupportMessageRequest request, UserPrincipal actor) {
        SupportTicket ticket = requireVisibleTicket(ticketId, actor);
        if (ticket.getStatus() != SupportTicketStatus.ACCEPTED) {
            throw new BusinessRuleException("Переписка доступна только по принятой заявке");
        }
        User sender = findUser(actor.getId());
        SupportMessage message = new SupportMessage(ticket, sender, request.message().trim());
        ticket.addMessage(message);
        messageRepository.save(message);
        ticket.setLastMessageAt(LocalDateTime.now());
        if (actor.isAdmin()) {
            notificationService.notifyOwner(ticket, SupportNotificationType.SUPPORT_NEW_MESSAGE,
                    sender.getFullName());
        } else {
            notificationService.notifyAdministrators(ticket, SupportNotificationType.SUPPORT_NEW_MESSAGE,
                    sender.getFullName());
        }
        return SupportTicketResponse.from(ticketRepository.findDetailedById(ticketId)
                .orElseThrow(() -> new NotFoundException("Обращение не найдено")));
    }

    @Transactional
    public SupportTicketResponse accept(Long ticketId, UserPrincipal actor) {
        SupportTicket ticket = requireAdminTicket(ticketId, actor);
        requireStatus(ticket, SupportTicketStatus.PENDING);
        ticket.setStatus(SupportTicketStatus.ACCEPTED);
        addSystemMessage(ticket, "Заявка принята");
        notificationService.notifyOwner(ticket, SupportNotificationType.SUPPORT_TICKET_ACCEPTED, null);
        return reloadTicket(ticketId);
    }

    @Transactional
    public SupportTicketResponse reject(Long ticketId, SupportTicketDecisionRequest request, UserPrincipal actor) {
        SupportTicket ticket = requireAdminTicket(ticketId, actor);
        requireStatus(ticket, SupportTicketStatus.PENDING);
        ticket.setStatus(SupportTicketStatus.REJECTED);
        addSystemMessage(ticket, "Заявка отклонена");
        SupportMessage reason = new SupportMessage(ticket, findUser(actor.getId()), request.reason().trim());
        ticket.addMessage(reason);
        messageRepository.save(reason);
        ticket.setLastMessageAt(LocalDateTime.now());
        notificationService.notifyOwner(ticket, SupportNotificationType.SUPPORT_TICKET_REJECTED, null);
        return reloadTicket(ticketId);
    }

    @Transactional
    public SupportTicketResponse resolve(Long ticketId, UserPrincipal actor) {
        SupportTicket ticket = requireAdminTicket(ticketId, actor);
        requireStatus(ticket, SupportTicketStatus.ACCEPTED);
        ticket.setStatus(SupportTicketStatus.RESOLVED);
        addSystemMessage(ticket, "Рассмотрено");
        notificationService.notifyOwner(ticket, SupportNotificationType.SUPPORT_TICKET_RESOLVED, null);
        return reloadTicket(ticketId);
    }

    private void addSystemMessage(SupportTicket ticket, String content) {
        SupportMessage message = SupportMessage.system(ticket, content);
        ticket.addMessage(message);
        messageRepository.save(message);
        ticket.setLastMessageAt(LocalDateTime.now());
    }

    private SupportTicket requireAdminTicket(Long id, UserPrincipal actor) {
        if (!actor.isAdmin()) {
            throw new ForbiddenOperationException("Недостаточно прав для выполнения операции");
        }
        return requireVisibleTicket(id, actor);
    }

    private void requireStatus(SupportTicket ticket, SupportTicketStatus expected) {
        if (ticket.getStatus() != expected) {
            throw new BusinessRuleException("Нельзя выполнить это действие для текущего статуса заявки");
        }
    }

    private SupportTicketResponse reloadTicket(Long ticketId) {
        return SupportTicketResponse.from(ticketRepository.findDetailedById(ticketId)
                .orElseThrow(() -> new NotFoundException("Обращение не найдено")));
    }

    private SupportTicket requireVisibleTicket(Long id, UserPrincipal actor) {
        SupportTicket ticket = ticketRepository.findDetailedById(id)
                .orElseThrow(() -> new NotFoundException("Обращение не найдено"));
        if (!actor.isAdmin() && !Objects.equals(ticket.getOwner().getId(), actor.getId())) {
            throw new ForbiddenOperationException("Это обращение доступно только его автору и администратору");
        }
        return ticket;
    }

    private SupportTicket requireTicketVisibility(Long id, UserPrincipal actor) {
        SupportTicket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Обращение не найдено"));
        if (!actor.isAdmin() && !Objects.equals(ticket.getOwner().getId(), actor.getId())) {
            throw new ForbiddenOperationException("Это обращение доступно только его автору и администратору");
        }
        return ticket;
    }

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
    }

    private List<AttachmentData> readAttachments(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            return List.of();
        }
        List<MultipartFile> submitted = files.stream().filter(file -> !file.isEmpty()).toList();
        if (submitted.size() > MAX_ATTACHMENTS) {
            throw new BusinessRuleException("Можно приложить не более 5 изображений");
        }

        List<AttachmentData> result = new ArrayList<>(submitted.size());
        for (MultipartFile file : submitted) {
            if (file.getSize() > MAX_ATTACHMENT_SIZE) {
                throw new BusinessRuleException("Размер одного изображения не должен превышать 5 МБ");
            }
            byte[] content;
            try {
                content = file.getBytes();
            } catch (IOException exception) {
                throw new IllegalStateException("Не удалось прочитать прикреплённый файл", exception);
            }
            String contentType = detectImageType(content);
            if (contentType == null) {
                throw new BusinessRuleException("Допускаются только изображения PNG и JPEG");
            }
            result.add(new AttachmentData(
                    safeFileName(file.getOriginalFilename(), contentType), contentType, content));
        }
        return result;
    }

    private String detectImageType(byte[] content) {
        if (content.length >= PNG_SIGNATURE.length
                && Arrays.equals(Arrays.copyOf(content, PNG_SIGNATURE.length), PNG_SIGNATURE)) {
            return "image/png";
        }
        if (content.length >= 3 && (content[0] & 0xff) == 0xff
                && (content[1] & 0xff) == 0xd8 && (content[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        return null;
    }

    private String safeFileName(String originalName, String contentType) {
        String fileName = originalName == null ? "" : originalName.replace('\\', '/');
        fileName = fileName.substring(fileName.lastIndexOf('/') + 1)
                .replaceAll("[\\p{Cntrl}]", "").trim();
        if (fileName.isBlank()) {
            fileName = contentType.equals("image/png") ? "image.png" : "image.jpg";
        }
        if (fileName.length() > 255) {
            fileName = fileName.substring(fileName.length() - 255);
        }
        return fileName;
    }

    private record AttachmentData(String fileName, String contentType, byte[] content) {
    }
}
