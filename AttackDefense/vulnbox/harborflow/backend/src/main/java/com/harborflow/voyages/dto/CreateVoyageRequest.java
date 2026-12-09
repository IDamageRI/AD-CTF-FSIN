package com.harborflow.voyages.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record CreateVoyageRequest(
        @NotNull UUID vesselId,
        @NotNull UUID departurePortId,
        @NotNull UUID arrivalPortId,
        @NotBlank @Size(max = 80) String voyageNumber,
        @NotNull @Future Instant plannedDepartureAt,
        @NotNull @Future Instant plannedArrivalAt
) {
}
