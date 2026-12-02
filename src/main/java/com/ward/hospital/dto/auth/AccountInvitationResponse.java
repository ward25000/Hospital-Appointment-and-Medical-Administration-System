package com.ward.hospital.dto.auth;

import com.ward.hospital.domain.Role;

import java.time.LocalDateTime;

public record AccountInvitationResponse(String code, Role role, LocalDateTime expiresAt) {
}
