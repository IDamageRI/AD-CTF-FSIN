package com.harborflow.integration.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateIntegrationPolicyRequest(
        @NotBlank String sourceCode,
        @NotBlank String entityType,
        @NotBlank String deduplicationMode,
        @NotBlank String validationMode,
        @NotBlank String conflictResolution,
        Object policy
) {
}
