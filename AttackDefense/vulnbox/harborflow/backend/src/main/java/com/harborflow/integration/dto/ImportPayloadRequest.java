package com.harborflow.integration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ImportPayloadRequest(
        @NotBlank String entityType,
        String externalId,
        @NotNull Object payload
) {
}
