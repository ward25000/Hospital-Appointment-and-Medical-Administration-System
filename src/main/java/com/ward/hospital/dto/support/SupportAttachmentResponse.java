package com.ward.hospital.dto.support;

import com.ward.hospital.domain.SupportAttachment;

public record SupportAttachmentResponse(
        Long id,
        String fileName,
        String contentType,
        long fileSize,
        String downloadUrl
) {

    public static SupportAttachmentResponse from(SupportAttachment attachment, Long ticketId, Long messageId) {
        return new SupportAttachmentResponse(
                attachment.getId(),
                attachment.getFileName(),
                attachment.getContentType(),
                attachment.getFileSize(),
                "/api/support/" + ticketId + "/messages/" + messageId + "/attachments/" + attachment.getId()
        );
    }
}
