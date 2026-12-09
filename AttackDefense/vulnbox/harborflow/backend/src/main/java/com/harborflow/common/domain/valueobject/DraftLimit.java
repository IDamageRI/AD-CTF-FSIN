package com.harborflow.common.domain.valueobject;

import java.math.BigDecimal;

public record DraftLimit(BigDecimal meters) {
    public DraftLimit {
        if (meters == null || meters.signum() <= 0) {
            throw new IllegalArgumentException("Draft limit must be positive");
        }
    }
}
