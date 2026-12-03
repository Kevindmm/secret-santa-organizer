package com.kdmm.secretsanta.dto;

import java.util.List;

/**
 * Public participant list plus the capabilities the Santa panel needs. They
 * avoid a second request and keep the password hash private.
 */
public record ParticipantListResponse(
        List<ParticipantDTO> participants,
        boolean passwordRequired,
        boolean recoveryAvailable
) {}
