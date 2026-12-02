package com.ward.hospital.dto.auth;

import com.ward.hospital.domain.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record InvitedRegistrationRequest(
        @NotNull Role role,
        @NotBlank @Size(max = 100) String invitationCode,
        @NotBlank
        @Pattern(regexp = "[A-Za-z0-9._-]{3,60}",
                message = "Логин: 3–60 латинских букв, цифр, точки, дефиса или подчёркивания")
        String username,
        @NotBlank @Size(min = 8, max = 100, message = "Пароль должен содержать от 8 до 100 символов")
        String password
) {
}
