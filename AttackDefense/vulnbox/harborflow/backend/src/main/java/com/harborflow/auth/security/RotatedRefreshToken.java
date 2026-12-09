package com.harborflow.auth.security;

import java.util.UUID;

public record RotatedRefreshToken(UUID userId, String refreshToken) {
}

