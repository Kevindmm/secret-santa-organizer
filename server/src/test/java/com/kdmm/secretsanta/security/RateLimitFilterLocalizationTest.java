package com.kdmm.secretsanta.security;

import com.kdmm.secretsanta.i18n.ApiMessages;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rate-limit filter runs before Spring MVC, so it negotiates the language
 * itself. This covers the 429 body and header without enabling the filter for
 * every other integration test.
 */
class RateLimitFilterLocalizationTest {

    @Test
    void tooManyRequestsAnswerInSpanish() throws Exception {
        MockHttpServletResponse response = run("es-ES,es;q=0.9");

        assertEquals(429, response.getStatus());
        assertEquals("es", response.getHeader("Content-Language"));
        assertTrue(response.getContentAsString().contains("Demasiadas solicitudes"));
    }

    @Test
    void tooManyRequestsAnswerInEnglish() throws Exception {
        MockHttpServletResponse response = run("en-US,en;q=0.9");

        assertEquals(429, response.getStatus());
        assertEquals("en", response.getHeader("Content-Language"));
        assertTrue(response.getContentAsString().contains("Too many requests"));
    }

    @Test
    void unsupportedLanguageFallsBackToSpanish() throws Exception {
        MockHttpServletResponse response = run("fr-FR");

        assertEquals(429, response.getStatus());
        assertEquals("es", response.getHeader("Content-Language"));
        assertTrue(response.getContentAsString().contains("Demasiadas solicitudes"));
    }

    private MockHttpServletResponse run(String acceptLanguage) throws Exception {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);

        // A zero create limit rejects the first request, which is enough to
        // exercise the localized 429 path.
        RateLimitFilter filter = new RateLimitFilter(
                new RateLimiter(), new ApiMessages(source),
                true, 0, 10, 3, 20, 10, 5, 5, 10);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/games");
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("Accept-Language", acceptLanguage);

        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
