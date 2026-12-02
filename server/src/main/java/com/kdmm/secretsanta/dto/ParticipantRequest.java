package com.kdmm.secretsanta.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ParticipantRequest(
        @NotBlank(message = "{validation.participant.name.required}")
        @Size(max = 100, message = "{validation.participant.name.size}")
        String name,
        @NotBlank(message = "{validation.participant.email.required}")
        @Email(message = "{validation.participant.email.invalid}")
        @Size(max = 254, message = "{validation.participant.email.size}")
        @Pattern(regexp = "^[^\\r\\n]*$",
                message = "{validation.participant.email.pattern}")
        String email,
        @Size(max = 1000, message = "{validation.participant.wishList.size}")
        String wishList
) {}
