package com.ward.hospital.dto.support;

import com.ward.hospital.domain.SupportFaqEntry;

import java.time.LocalDateTime;

public record SupportFaqEntryResponse(
        Long id,
        String question,
        String answer,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static SupportFaqEntryResponse from(SupportFaqEntry entry) {
        return new SupportFaqEntryResponse(
                entry.getId(),
                entry.getQuestion(),
                entry.getAnswer(),
                entry.getCreatedAt(),
                entry.getUpdatedAt()
        );
    }
}
