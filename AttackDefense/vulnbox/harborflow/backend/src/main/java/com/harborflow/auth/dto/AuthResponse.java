package com.harborflow.auth.dto;

import java.time.Instant;
import java.util.UUID;

public record AuthResponse(UUID userId, String email, String username, String tokenType, String accessToken, String refreshToken, Instant expiresAt) {
}
