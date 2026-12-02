package com.kdmm.secretsanta.exception;

/**
 * A domain exception whose public response text is resolved from the message
 * bundles. The exception message stays as an internal diagnostic for logs.
 */
public interface LocalizedException {

    String getMessageKey();

    default Object[] getMessageArgs() {
        return new Object[0];
    }
}
