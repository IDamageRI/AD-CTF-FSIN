package com.harborflow.documents.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateDocumentRequest(
        @NotBlank String targetType,
        @NotNull UUID targetId,
        @NotBlank String title,
        @NotBlank String documentType,
        @NotBlank String filePath,
        String contentBase64
) {
}
