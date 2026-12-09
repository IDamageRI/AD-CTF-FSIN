package com.harborflow.common.domain.valueobject;

public record CargoHazardClass(String code) {
    public CargoHazardClass {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Cargo hazard class is required");
        }
    }
}
