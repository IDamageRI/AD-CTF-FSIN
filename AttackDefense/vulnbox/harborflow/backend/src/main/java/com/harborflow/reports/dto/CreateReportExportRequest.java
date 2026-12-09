package com.harborflow.reports.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateReportExportRequest(
        @NotBlank String exportType,
        @NotBlank String targetType,
        @NotNull UUID targetId,
        String outputFormat
) {
}
