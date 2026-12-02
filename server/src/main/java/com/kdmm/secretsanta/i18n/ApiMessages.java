package com.kdmm.secretsanta.i18n;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Resolves API copy from the request locale. Controllers and filters go through
 * this class so every message follows the same fallback rules.
 */
@Component
public class ApiMessages {

    private final MessageSource messageSource;

    public ApiMessages(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    public String get(String key, Object... args) {
        return get(LocaleContextHolder.getLocale(), key, args);
    }

    public String get(Locale locale, String key, Object... args) {
        // A missing key returns the key instead of throwing, so an incomplete
        // translation never turns a normal 4xx into a 500.
        return messageSource.getMessage(key, args, key, locale);
    }
}
