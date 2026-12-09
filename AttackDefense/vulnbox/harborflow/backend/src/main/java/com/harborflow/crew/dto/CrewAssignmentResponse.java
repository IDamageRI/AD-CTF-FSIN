package com.harborflow.crew.dto;

import java.time.Instant;
import java.util.UUID;

public record CrewAssignmentResponse(UUID id, UUID organizationId, UUID crewMemberId, UUID vesselId, Instant assignedFrom, Instant assignedUntil, String status) {
}
