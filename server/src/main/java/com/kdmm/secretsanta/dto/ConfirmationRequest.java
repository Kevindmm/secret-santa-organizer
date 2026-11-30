package com.kdmm.secretsanta.dto;

import jakarta.validation.constraints.NotBlank;

public record ConfirmationRequest(@NotBlank String token) {
}
