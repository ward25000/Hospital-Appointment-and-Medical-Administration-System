package com.ward.hospital.dto.support;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SupportMessageRequest(
        @NotBlank(message = "Введите сообщение")
        @Size(max = 4000, message = "Сообщение не должно превышать 4000 символов")
        String message
) {
}
