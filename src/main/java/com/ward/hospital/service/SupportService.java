package com.ward.hospital.service;

import com.ward.hospital.domain.Role;
import com.ward.hospital.domain.SupportMessage;
import com.ward.hospital.domain.SupportTicket;
import com.ward.hospital.domain.User;
import com.ward.hospital.dto.support.SupportMessageRequest;
import com.ward.hospital.dto.support.SupportTicketCreateRequest;
import com.ward.hospital.dto.support.SupportTicketResponse;
import com.ward.hospital.dto.support.SupportTicketSummaryResponse;
import com.ward.hospital.exception.ForbiddenOperationException;
import com.ward.hospital.exception.NotFoundException;
import com.ward.hospital.repository.SupportMessageRepository;
import com.ward.hospital.repository.SupportTicketRepository;
import com.ward.hospital.repository.UserRepository;
import com.ward.hospital.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class SupportService {

    private final SupportTicketRepository ticketRepository;
    private final SupportMessageRepository messageRepository;
    private final UserRepository userRepository;

    public SupportService(SupportTicketRepository ticketRepository,
                          SupportMessageRepository messageRepository,
                          UserRepository userRepository) {
        this.ticketRepository = ticketRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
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
    public SupportTicketResponse createTicket(SupportTicketCreateRequest request, UserPrincipal actor) {
        if (actor.getRole() == Role.ADMIN) {
            throw new ForbiddenOperationException("Администратор может отвечать на обращения, но не создавать их");
        }
        User owner = findUser(actor.getId());
        LocalDateTime now = LocalDateTime.now();
        SupportTicket ticket = ticketRepository.save(new SupportTicket(owner, request.subject().trim(), now));
        SupportMessage message = new SupportMessage(ticket, owner, request.message().trim());
        ticket.addMessage(message);
        messageRepository.save(message);
        return SupportTicketResponse.from(ticketRepository.findDetailedById(ticket.getId())
                .orElseThrow(() -> new NotFoundException("Обращение не найдено")));
    }

    @Transactional
    public SupportTicketResponse addMessage(Long ticketId, SupportMessageRequest request, UserPrincipal actor) {
        SupportTicket ticket = requireVisibleTicket(ticketId, actor);
        User sender = findUser(actor.getId());
        SupportMessage message = new SupportMessage(ticket, sender, request.message().trim());
        ticket.addMessage(message);
        messageRepository.save(message);
        ticket.setLastMessageAt(LocalDateTime.now());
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

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
    }
}
