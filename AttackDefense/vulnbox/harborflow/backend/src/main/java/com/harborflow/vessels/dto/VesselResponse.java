package com.harborflow.vessels.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record VesselResponse(
        UUID id,
        UUID organizationId,
        String imoNumber,
        String mmsi,
        String name,
        String type,
        String flagCountry,
        Integer buildYear,
        Integer grossTonnage,
        BigDecimal deadweight,
        BigDecimal cargoCapacity,
        BigDecimal maxDraft,
        String status
) {
}
