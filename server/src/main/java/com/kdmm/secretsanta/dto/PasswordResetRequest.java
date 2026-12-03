package com.kdmm.secretsanta.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetRequest(
        @NotBlank(message = "{validation.game.ownerEmail.required}")
        @Email(message = "{validation.game.ownerEmail.invalid}")
        @Size(max = 255, message = "{validation.game.ownerEmail.size}")
        String email
) {}
