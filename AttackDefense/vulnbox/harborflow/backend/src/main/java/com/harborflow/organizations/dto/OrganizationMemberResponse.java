package com.harborflow.organizations.dto;

import java.util.UUID;

public record OrganizationMemberResponse(UUID organizationId, UUID userId, String email, String roleCode) {
}
