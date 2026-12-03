package com.kdmm.secretsanta.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record GameRequest(
        @NotBlank(message = "{validation.game.name.required}")
        @Size(max = 100, message = "{validation.game.name.size}")
        String name,
        @PositiveOrZero(message = "{validation.game.maxPrice.positive}")
        BigDecimal maxPrice,
        LocalDate exchangeDate,
        @NotBlank(message = "{validation.game.password.required}")
        @Size(min = 6, max = 128, message = "{validation.game.password.size}")
        String adminPassword,
        // Used only to recover the organizer password; no account is created.
        @NotBlank(message = "{validation.game.ownerEmail.required}")
        @Email(message = "{validation.game.ownerEmail.invalid}")
        @Size(max = 255, message = "{validation.game.ownerEmail.size}")
        String ownerEmail
) {}
