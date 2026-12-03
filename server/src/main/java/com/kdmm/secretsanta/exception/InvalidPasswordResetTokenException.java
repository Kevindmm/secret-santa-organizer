package com.kdmm.secretsanta.exception;

/**
 * The password reset link is unknown, malformed or has expired. The same
 * answer is returned for every case.
 */
public class InvalidPasswordResetTokenException extends RuntimeException
        implements LocalizedException {

    public InvalidPasswordResetTokenException() {
        super("Invalid or expired password reset token");
    }

    @Override
    public String getMessageKey() {
        return "error.passwordReset.invalid";
    }
}
