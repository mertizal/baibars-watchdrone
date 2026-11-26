package com.dronewatch.api.auth.dto;

import com.dronewatch.api.user.model.UserRole;

import java.time.Instant;
import java.util.UUID;

public record LoginResponse(
        String accessToken,
        String tokenType,
        Instant expiresAt,
        UserSummary user
) {
    public record UserSummary(UUID id, String email, String displayName, UserRole role) {
    }
}
