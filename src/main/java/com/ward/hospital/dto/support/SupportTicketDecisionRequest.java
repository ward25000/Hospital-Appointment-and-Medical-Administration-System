package com.ward.hospital.dto.support;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SupportTicketDecisionRequest(
        @NotBlank(message = "Укажите причину отклонения")
        @Size(max = 4000, message = "Сообщение не должно превышать 4000 символов")
        String reason
) {
}
