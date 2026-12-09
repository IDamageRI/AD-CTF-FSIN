package com.harborflow.maintenance.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record CompleteMaintenanceEventRequest(@NotNull Instant completedAt, String notes) {
}
