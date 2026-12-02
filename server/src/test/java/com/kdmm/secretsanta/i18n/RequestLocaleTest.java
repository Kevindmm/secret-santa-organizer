package com.kdmm.secretsanta.i18n;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RequestLocaleTest {

    @Test
    void missingHeaderUsesSpanish() {
        assertEquals(Locale.forLanguageTag("es"), RequestLocale.from(null));
        assertEquals(Locale.forLanguageTag("es"), RequestLocale.from("  "));
    }

    @Test
    void regionalTagsMatchTheirBaseLanguage() {
        assertEquals(Locale.ENGLISH, RequestLocale.from("en-US,en;q=0.9"));
        assertEquals(Locale.forLanguageTag("es"), RequestLocale.from("es-ES,es;q=0.9"));
    }

    @Test
    void weightsChooseTheMostPreferredSupportedLanguage() {
        assertEquals(Locale.ENGLISH, RequestLocale.from("fr;q=1.0,en;q=0.8,es;q=0.5"));
    }

    @Test
    void unsupportedOrMalformedHeadersFallBackToSpanish() {
        assertEquals(Locale.forLanguageTag("es"), RequestLocale.from("fr-FR,fr;q=0.9"));
        assertEquals(Locale.forLanguageTag("es"), RequestLocale.from("not a language"));
    }
}
