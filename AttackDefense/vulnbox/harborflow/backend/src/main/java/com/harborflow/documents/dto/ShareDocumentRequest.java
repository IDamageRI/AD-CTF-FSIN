package com.harborflow.documents.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Instant;

public record ShareDocumentRequest(
        @NotNull @Future Instant expiresAt,
        @Positive int maxUses
) {
}
