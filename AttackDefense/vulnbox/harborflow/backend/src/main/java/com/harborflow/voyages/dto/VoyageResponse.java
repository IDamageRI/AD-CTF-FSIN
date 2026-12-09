package com.harborflow.voyages.dto;

import java.time.Instant;
import java.util.UUID;

public record VoyageResponse(
        UUID id,
        UUID organizationId,
        UUID vesselId,
        UUID departurePortId,
        UUID arrivalPortId,
        String voyageNumber,
        Instant plannedDepartureAt,
        Instant plannedArrivalAt,
        String status
) {
}
