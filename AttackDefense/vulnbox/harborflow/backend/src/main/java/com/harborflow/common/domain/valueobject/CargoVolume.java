package com.harborflow.common.domain.valueobject;

import java.math.BigDecimal;

public record CargoVolume(BigDecimal value) {
    public CargoVolume {
        if (value == null || value.signum() <= 0) {
            throw new IllegalArgumentException("Cargo volume must be positive");
        }
    }
}
