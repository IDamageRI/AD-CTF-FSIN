package com.harborflow.auth.dto;

import java.util.UUID;

public record CurrentUserResponse(UUID userId, String email, String username) {
}
