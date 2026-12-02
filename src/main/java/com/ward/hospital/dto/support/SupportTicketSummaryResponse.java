package com.ward.hospital.dto.support;

import com.ward.hospital.domain.SupportTicket;

import java.time.LocalDateTime;

public record SupportTicketSummaryResponse(
        Long id,
        String subject,
        Long ownerId,
        String ownerName,
        String ownerRole,
        LocalDateTime createdAt,
        LocalDateTime lastMessageAt,
        long messageCount
) {

    public static SupportTicketSummaryResponse from(SupportTicket ticket, long messageCount) {
        return new SupportTicketSummaryResponse(
                ticket.getId(),
                ticket.getSubject(),
                ticket.getOwner().getId(),
                ticket.getOwner().getFullName(),
                ticket.getOwner().getRole().getLabel(),
                ticket.getCreatedAt(),
                ticket.getLastMessageAt(),
                messageCount
        );
    }
}
