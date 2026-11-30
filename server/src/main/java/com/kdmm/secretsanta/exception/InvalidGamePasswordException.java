package com.kdmm.secretsanta.exception;

/**
 * Wrong or missing organizer password for a protected game.
 */
public class InvalidGamePasswordException extends RuntimeException {
    public InvalidGamePasswordException() {
        super("La contraseña de organizador no es correcta.");
    }
}
