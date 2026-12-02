package com.ward.hospital.dto.support;

public record SupportAttachmentDownload(
        String fileName,
        String contentType,
        byte[] content
) {
}
