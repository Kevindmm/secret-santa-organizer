package com.kdmm.secretsanta.exception;

public class ParticipantLimitException extends RuntimeException implements LocalizedException {

    private final int limit;

    public ParticipantLimitException(int limit) {
        super("Participant limit reached: " + limit);
        this.limit = limit;
    }

    @Override
    public String getMessageKey() {
        return "error.participants.limit";
    }

    @Override
    public Object[] getMessageArgs() {
        return new Object[]{limit};
    }
}
