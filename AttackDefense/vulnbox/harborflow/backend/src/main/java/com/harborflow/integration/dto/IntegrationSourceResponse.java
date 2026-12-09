package com.harborflow.integration.dto;

import java.util.UUID;

public record IntegrationSourceResponse(UUID id, UUID organizationId, String sourceCode, String name, String status, String settings) {
}
