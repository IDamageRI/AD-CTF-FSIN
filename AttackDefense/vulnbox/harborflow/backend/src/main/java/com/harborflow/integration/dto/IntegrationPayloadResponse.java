package com.harborflow.integration.dto;

import java.util.UUID;

public record IntegrationPayloadResponse(
        UUID id,
        UUID organizationId,
        String sourceCode,
        String entityType,
        String externalId,
        String processingStatus,
        UUID jobId
) {
}
