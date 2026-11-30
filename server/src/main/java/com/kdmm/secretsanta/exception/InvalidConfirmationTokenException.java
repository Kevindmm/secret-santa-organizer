package com.kdmm.secretsanta.exception;

/**
 * The confirmation link is unknown, malformed or has expired. Both cases share
 * the same answer so the API does not reveal which one it is.
 */
public class InvalidConfirmationTokenException extends RuntimeException {
    public InvalidConfirmationTokenException() {
        super("El enlace de confirmación no es válido o ha caducado.");
    }
}
