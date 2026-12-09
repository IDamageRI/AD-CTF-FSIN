package com.harborflow.auth.security;

import java.time.Instant;
import java.util.UUID;

public record JwtPrincipal(UUID userId, String email, String username, Instant expiresAt) {
}
