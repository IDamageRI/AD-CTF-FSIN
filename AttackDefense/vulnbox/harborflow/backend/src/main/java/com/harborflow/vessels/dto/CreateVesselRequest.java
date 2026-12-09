package com.harborflow.vessels.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateVesselRequest(
        @NotBlank @Pattern(regexp = "^IMO\\d{7}$") String imoNumber,
        @Size(max = 16) String mmsi,
        @NotBlank @Size(max = 160) String name,
        @NotBlank @Size(max = 80) String type,
        @Size(max = 80) String flagCountry,
        @Positive Integer buildYear,
        @Positive Integer grossTonnage,
        @Positive BigDecimal deadweight,
        @Positive BigDecimal cargoCapacity,
        @Positive BigDecimal maxDraft
) {
}
