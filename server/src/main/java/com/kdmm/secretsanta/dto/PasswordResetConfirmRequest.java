package com.kdmm.secretsanta.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetConfirmRequest(
        @NotBlank(message = "{validation.passwordReset.token.required}")
        String token,
        @NotBlank(message = "{validation.game.password.required}")
        @Size(min = 6, max = 128, message = "{validation.game.password.size}")
        String newPassword
) {}
