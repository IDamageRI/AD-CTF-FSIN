package com.harborflow.integration.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateIntegrationSourceRequest(@NotBlank String sourceCode, @NotBlank String name, Object settings) {
}
