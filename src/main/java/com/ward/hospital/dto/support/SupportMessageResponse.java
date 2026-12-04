package com.ward.hospital.dto.support;

import com.ward.hospital.domain.SupportMessage;
import com.ward.hospital.domain.SupportMessageType;
import com.ward.hospital.i18n.I18n;

import java.time.LocalDateTime;
import java.util.List;

public record SupportMessageResponse(
        Long id,
        Long senderId,
        String senderName,
        String senderRole,
        SupportMessageType type,
        String content,
        LocalDateTime createdAt,
        List<SupportAttachmentResponse> attachments
) {

    public static SupportMessageResponse from(SupportMessage message) {
        return new SupportMessageResponse(
                message.getId(),
                message.getSender() == null ? null : message.getSender().getId(),
                message.getSender() == null ? I18n.t("Система") : message.getSender().getFullName(),
                message.getSender() == null ? null : message.getSender().getRole().getLabel(),
                message.getType(),
                message.getType() == SupportMessageType.SYSTEM
                        ? I18n.t(message.getContent())
                        : message.getContent(),
                message.getCreatedAt(),
                message.getAttachments().stream()
                        .map(attachment -> SupportAttachmentResponse.from(
                                attachment, message.getTicket().getId(), message.getId()))
                        .toList()
        );
    }
}
