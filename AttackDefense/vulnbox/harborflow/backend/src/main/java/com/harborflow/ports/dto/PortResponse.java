package com.harborflow.ports.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record PortResponse(UUID id, UUID organizationId, String code, String name, String country, String city, BigDecimal maxDraft, String status) {
}
