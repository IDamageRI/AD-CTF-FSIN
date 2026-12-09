package com.harborflow.documents.dto;

import java.util.UUID;

public record DocumentResponse(
        UUID id,
        UUID organizationId,
        String targetType,
        UUID targetId,
        String title,
        String documentType,
        String status,
        int latestVersion,
        String filePath
) {
}
