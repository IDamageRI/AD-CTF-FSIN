package com.harborflow.cargo.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record CargoOrderResponse(
        UUID id,
        UUID organizationId,
        UUID voyageId,
        String customerName,
        String cargoType,
        BigDecimal weight,
        BigDecimal volume,
        BigDecimal quotedPrice,
        String currency,
        String hazardousClass,
        String status,
        String trackingToken
) {
}
