package com.kdmm.secretsanta.exception;

public class AlreadyAssignedException extends RuntimeException implements LocalizedException {

    public AlreadyAssignedException(String gameId) {
        super("Game already assigned: " + gameId);
    }

    @Override
    public String getMessageKey() {
        return "error.game.alreadyAssigned";
    }
}
