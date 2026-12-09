package com.harborflow.common.domain.valueobject;

import java.math.BigDecimal;

public record CargoWeight(BigDecimal value) {
    public CargoWeight {
        if (value == null || value.signum() <= 0) {
            throw new IllegalArgumentException("Cargo weight must be positive");
        }
    }
}
