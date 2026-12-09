package com.harborflow.integration.dto;

import java.util.UUID;

public record IntegrationPolicyResponse(UUID id, UUID organizationId, String sourceCode, String entityType, String deduplicationMode, String validationMode, String conflictResolution, String policy) {
}
