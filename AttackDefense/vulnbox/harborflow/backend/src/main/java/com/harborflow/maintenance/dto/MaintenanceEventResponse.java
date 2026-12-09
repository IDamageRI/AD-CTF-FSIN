package com.harborflow.maintenance.dto;

import java.time.Instant;
import java.util.UUID;

public record MaintenanceEventResponse(
        UUID id,
        UUID organizationId,
        UUID vesselId,
        String eventType,
        Instant scheduledAt,
        Instant completedAt,
        String status,
        String notes
) {
}
