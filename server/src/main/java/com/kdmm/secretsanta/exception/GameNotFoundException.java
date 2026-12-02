package com.kdmm.secretsanta.exception;

public class GameNotFoundException extends RuntimeException implements LocalizedException {

    public GameNotFoundException(String gameId) {
        super("Game not found: " + gameId);
    }

    @Override
    public String getMessageKey() {
        return "error.game.notFound";
    }
}
