package com.kdmm.secretsanta.exception;

/**
 * Wrong or missing organizer password for a protected game.
 */
public class InvalidGamePasswordException extends RuntimeException implements LocalizedException {

    public InvalidGamePasswordException() {
        super("Invalid organizer password");
    }

    @Override
    public String getMessageKey() {
        return "error.game.password.invalid";
    }
}
