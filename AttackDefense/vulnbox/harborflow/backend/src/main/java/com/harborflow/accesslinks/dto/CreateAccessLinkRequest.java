package com.harborflow.accesslinks.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Instant;
import java.util.UUID;

public record CreateAccessLinkRequest(
        @NotBlank String targetType,
        @NotNull UUID targetId,
        @NotBlank String linkType,
        @NotNull @Future Instant expiresAt,
        @Positive int maxUses
) {
}
