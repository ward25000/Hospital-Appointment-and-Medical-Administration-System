package com.ward.hospital.service;

import com.ward.hospital.domain.Role;
import com.ward.hospital.domain.SupportNotification;
import com.ward.hospital.domain.SupportNotificationType;
import com.ward.hospital.domain.SupportTicket;
import com.ward.hospital.domain.User;
import com.ward.hospital.dto.support.SupportNotificationResponse;
import com.ward.hospital.exception.ForbiddenOperationException;
import com.ward.hospital.exception.NotFoundException;
import com.ward.hospital.repository.SupportNotificationRepository;
import com.ward.hospital.repository.UserRepository;
import com.ward.hospital.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class SupportNotificationService {

    private final SupportNotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public SupportNotificationService(SupportNotificationRepository notificationRepository,
                                      UserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    public List<SupportNotificationResponse> findUnread(UserPrincipal actor) {
        return notificationRepository
                .findAllByRecipientIdAndReadAtIsNullOrderByCreatedAtAscIdAsc(actor.getId())
                .stream()
                .map(SupportNotificationResponse::from)
                .toList();
    }

    @Transactional
    public void markRead(Long id, UserPrincipal actor) {
        SupportNotification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Уведомление не найдено"));
        if (!notification.getRecipient().getId().equals(actor.getId())) {
            throw new ForbiddenOperationException("Это уведомление адресовано другому пользователю");
        }
        notification.markRead();
    }

    @Transactional
    public void notifyAdministrators(SupportTicket ticket, SupportNotificationType type, String senderName) {
        notifyUsers(userRepository.findAllByRoleAndEnabledTrue(Role.ADMIN), ticket,
                type, senderName);
    }

    @Transactional
    public void notifyOwner(SupportTicket ticket, SupportNotificationType type, String senderName) {
        notificationRepository.save(new SupportNotification(ticket.getOwner(), ticket, type, senderName));
    }

    @Transactional
    public void deleteForTicket(Long ticketId) {
        notificationRepository.deleteAllByTicketId(ticketId);
    }

    private void notifyUsers(List<User> users, SupportTicket ticket, SupportNotificationType type,
                             String senderName) {
        users.stream()
                .map(user -> new SupportNotification(user, ticket, type, senderName))
                .forEach(notificationRepository::save);
    }
}
