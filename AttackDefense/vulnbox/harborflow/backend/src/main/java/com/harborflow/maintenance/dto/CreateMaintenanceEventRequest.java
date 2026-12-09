package com.harborflow.maintenance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

public record CreateMaintenanceEventRequest(
        @NotNull UUID vesselId,
        @NotBlank String eventType,
        @NotNull Instant scheduledAt,
        String notes
) {
}
