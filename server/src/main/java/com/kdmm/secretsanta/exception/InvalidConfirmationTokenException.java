package com.kdmm.secretsanta.exception;

/**
 * The confirmation link is unknown, malformed or has expired. Both cases share
 * the same answer so the API does not reveal which one it is.
 */
public class InvalidConfirmationTokenException extends RuntimeException implements LocalizedException {

    public InvalidConfirmationTokenException() {
        super("Invalid or expired confirmation token");
    }

    @Override
    public String getMessageKey() {
        return "error.confirmation.invalid";
    }
}
