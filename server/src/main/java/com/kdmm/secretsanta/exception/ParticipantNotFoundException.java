package com.kdmm.secretsanta.exception;

public class ParticipantNotFoundException extends RuntimeException implements LocalizedException {

    public ParticipantNotFoundException(Long participantId) {
        super("Participant not found: " + participantId);
    }

    @Override
    public String getMessageKey() {
        return "error.participant.notFound";
    }
}
