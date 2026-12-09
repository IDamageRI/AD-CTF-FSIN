package com.harborflow.common.domain.valueobject;

import java.time.Instant;

public record VoyageWindow(Instant departureAt, Instant arrivalAt) {
    public VoyageWindow {
        if (departureAt == null || arrivalAt == null || !arrivalAt.isAfter(departureAt)) {
            throw new IllegalArgumentException("Voyage arrival must be after departure");
        }
    }
}
