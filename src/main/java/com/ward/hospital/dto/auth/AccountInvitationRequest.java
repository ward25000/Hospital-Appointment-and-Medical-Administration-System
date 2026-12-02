package com.ward.hospital.dto.auth;

import com.ward.hospital.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AccountInvitationRequest(
        @NotNull Role role,
        @Size(max = 120) String fullName,
        @Size(max = 80) String firstName,
        @Size(max = 80) String lastName,
        @Size(max = 80) String middleName,
        @Email @Size(max = 160) String email,
        @Pattern(regexp = "^\\+?[0-9\\s\\-()]{7,30}$") String phone,
        @Size(max = 30) String office,
        @Size(max = 1000) String bio,
        Long specializationId
) {
}
