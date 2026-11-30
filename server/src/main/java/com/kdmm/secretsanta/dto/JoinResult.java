package com.kdmm.secretsanta.dto;

/**
 * Outcome of a join attempt. The frontend uses it to tell the participant
 * whether a confirmation email was just sent, was sent a moment ago, or could
 * not be delivered.
 */
public record JoinResult(Outcome outcome) {

    public enum Outcome {
        CONFIRMATION_SENT,
        ALREADY_PENDING,
        EMAIL_FAILED
    }
}
