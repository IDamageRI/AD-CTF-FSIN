package com.harborflow.crew.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

public record AssignCrewRequest(@NotNull UUID crewMemberId, @NotNull UUID vesselId, @NotNull Instant assignedFrom, Instant assignedUntil) {
}
