package com.ward.hospital.dto.support;

import com.ward.hospital.domain.SupportTicket;
import com.ward.hospital.domain.SupportTicketStatus;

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
        SupportTicketStatus status,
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
                ticket.getStatus(),
                ticket.getMessages().stream().map(SupportMessageResponse::from).toList()
        );
    }
}
