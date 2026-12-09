package com.harborflow.crew.dto;

import java.time.Instant;
import java.util.UUID;

public record CrewMemberResponse(UUID id, UUID organizationId, String fullName, String rankCode, String email, Instant certificateExpiresAt, String status) {
}
