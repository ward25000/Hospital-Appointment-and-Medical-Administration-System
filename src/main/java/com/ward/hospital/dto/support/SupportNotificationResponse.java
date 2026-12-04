package com.ward.hospital.dto.support;

import com.ward.hospital.domain.SupportNotification;
import com.ward.hospital.domain.SupportNotificationType;

import java.time.LocalDateTime;

public record SupportNotificationResponse(
        Long id,
        Long ticketId,
        String ticketSubject,
        SupportNotificationType type,
        String senderName,
        LocalDateTime createdAt
) {

    public static SupportNotificationResponse from(SupportNotification notification) {
        return new SupportNotificationResponse(
                notification.getId(),
                notification.getTicket().getId(),
                notification.getTicket().getSubject(),
                notification.getType(),
                notification.getSenderName(),
                notification.getCreatedAt()
        );
    }
}
