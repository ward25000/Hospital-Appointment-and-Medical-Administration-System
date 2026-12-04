package com.ward.hospital.dto.support;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SupportFaqEntryRequest(
        @NotBlank(message = "Укажите вопрос")
        @Size(max = 300, message = "Вопрос не должен превышать 300 символов")
        String question,

        @NotBlank(message = "Укажите ответ")
        @Size(max = 4000, message = "Ответ не должен превышать 4000 символов")
        String answer
) {
}
