package com.harborflow.ports.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreatePortRequest(
        @NotBlank @Size(max = 16) String code,
        @NotBlank @Size(max = 160) String name,
        @Size(max = 80) String country,
        @Size(max = 80) String city,
        @Positive BigDecimal maxDraft
) {
}
