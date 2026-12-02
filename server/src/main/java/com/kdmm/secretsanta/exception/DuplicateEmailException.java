package com.kdmm.secretsanta.exception;

import com.kdmm.secretsanta.util.EmailMasker;

public class DuplicateEmailException extends RuntimeException implements LocalizedException {

    public DuplicateEmailException(String email, String gameId) {
        super("Email already registered: recipient=" + EmailMasker.mask(email)
                + ", game=" + gameId);
    }

    @Override
    public String getMessageKey() {
        return "error.email.duplicate";
    }
}
