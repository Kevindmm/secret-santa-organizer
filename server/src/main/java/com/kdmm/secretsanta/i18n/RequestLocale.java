package com.kdmm.secretsanta.i18n;

import java.util.Locale;

/**
 * Locale negotiation for code that runs before Spring MVC sets
 * LocaleContextHolder, such as the rate-limit servlet filter.
 */
public final class RequestLocale {

    public static final Locale DEFAULT = Locale.forLanguageTag("es");

    private RequestLocale() {
    }

    public static Locale from(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return DEFAULT;
        }

        try {
            return Locale.LanguageRange.parse(acceptLanguage).stream()
                    .filter(range -> range.getWeight() > 0)
                    .map(range -> match(range.getRange()))
                    .filter(locale -> locale != null)
                    .findFirst()
                    .orElse(DEFAULT);
        } catch (IllegalArgumentException ignored) {
            // A malformed header is a client mistake, not a server error.
            return DEFAULT;
        }
    }

    private static Locale match(String range) {
        String tag = range.toLowerCase(Locale.ROOT);
        if (tag.equals("en") || tag.startsWith("en-")) {
            return Locale.ENGLISH;
        }
        if (tag.equals("es") || tag.startsWith("es-")) {
            return Locale.forLanguageTag("es");
        }
        return null;
    }
}
