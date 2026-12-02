package com.ward.hospital.dto.support;

import com.ward.hospital.domain.SupportMessage;

import java.time.LocalDateTime;
import java.util.List;

public record SupportMessageResponse(
        Long id,
        Long senderId,
        String senderName,
        String senderRole,
        String content,
        LocalDateTime createdAt,
        List<SupportAttachmentResponse> attachments
) {

    public static SupportMessageResponse from(SupportMessage message) {
        return new SupportMessageResponse(
                message.getId(),
                message.getSender().getId(),
                message.getSender().getFullName(),
                message.getSender().getRole().getLabel(),
                message.getContent(),
                message.getCreatedAt(),
                message.getAttachments().stream()
                        .map(attachment -> SupportAttachmentResponse.from(
                                attachment, message.getTicket().getId(), message.getId()))
                        .toList()
        );
    }
}
