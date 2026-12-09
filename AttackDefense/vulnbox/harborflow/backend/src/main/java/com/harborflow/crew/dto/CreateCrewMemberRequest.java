package com.harborflow.crew.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public record CreateCrewMemberRequest(
        @NotBlank String fullName,
        @NotBlank String rankCode,
        @Email String email,
        Instant certificateExpiresAt
) {
}
