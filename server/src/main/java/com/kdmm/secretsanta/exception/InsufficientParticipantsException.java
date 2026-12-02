package com.kdmm.secretsanta.exception;

public class InsufficientParticipantsException extends RuntimeException implements LocalizedException {

    private final int current;
    private final int required;

    public InsufficientParticipantsException(int current, int required) {
        super("Not enough confirmed participants: current=" + current + ", required=" + required);
        this.current = current;
        this.required = required;
    }

    @Override
    public String getMessageKey() {
        return "error.participants.insufficient";
    }

    @Override
    public Object[] getMessageArgs() {
        return new Object[]{required, current};
    }
}
