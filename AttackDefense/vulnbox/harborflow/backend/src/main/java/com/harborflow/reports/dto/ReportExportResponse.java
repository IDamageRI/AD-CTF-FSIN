package com.harborflow.reports.dto;

import java.time.Instant;
import java.util.UUID;

public record ReportExportResponse(
        UUID id,
        UUID organizationId,
        String exportType,
        String targetType,
        UUID targetId,
        String outputFormat,
        String status,
        String downloadToken,
        Instant expiresAt,
        String filePath,
        String signature,
        Instant completedAt
) {
}
