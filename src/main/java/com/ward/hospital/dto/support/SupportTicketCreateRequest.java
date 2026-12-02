package com.ward.hospital.dto.support;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SupportTicketCreateRequest(
        @NotBlank(message = "Укажите тему обращения")
        @Size(max = 160, message = "Тема обращения не должна превышать 160 символов")
        String subject,

        @NotBlank(message = "Опишите проблему")
        @Size(max = 4000, message = "Сообщение не должно превышать 4000 символов")
        String message
) {
}
