package com.harborflow.integration.dto;

import java.util.UUID;

public record ImportManifestResponse(UUID id, UUID organizationId, String sourceCode, String entityType, String externalIdField, String manifest) {
}
