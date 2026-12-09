package com.harborflow.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record SsoExchangeRequest(@NotBlank String partnerAssertion) {
}
