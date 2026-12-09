package com.harborflow.integration.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateImportManifestRequest(@NotBlank String sourceCode, @NotBlank String entityType, String externalIdField, Object manifest) {
}
