package com.harborflow.cargo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateCargoOrderRequest(
        @NotNull UUID voyageId,
        @NotBlank String customerName,
        @NotBlank String cargoType,
        @NotNull @Positive BigDecimal weight,
        @Positive BigDecimal volume,
        @Positive BigDecimal quotedPrice,
        @Size(min = 3, max = 3) String currency,
        @Size(max = 32) String hazardousClass
) {
}
