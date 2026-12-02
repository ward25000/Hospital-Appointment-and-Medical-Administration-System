package com.ward.hospital.dto.support;

import com.ward.hospital.domain.SupportTicket;

import java.time.LocalDateTime;
import java.util.List;

public record SupportTicketResponse(
        Long id,
        String subject,
        Long ownerId,
        String ownerName,
        String ownerRole,
        LocalDateTime createdAt,
        LocalDateTime lastMessageAt,
        List<SupportMessageResponse> messages
) {

    public static SupportTicketResponse from(SupportTicket ticket) {
        return new SupportTicketResponse(
                ticket.getId(),
                ticket.getSubject(),
                ticket.getOwner().getId(),
                ticket.getOwner().getFullName(),
                ticket.getOwner().getRole().getLabel(),
                ticket.getCreatedAt(),
                ticket.getLastMessageAt(),
                ticket.getMessages().stream().map(SupportMessageResponse::from).toList()
        );
    }
}
