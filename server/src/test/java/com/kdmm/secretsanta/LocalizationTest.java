package com.kdmm.secretsanta;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks that API errors and Bean Validation messages follow Accept-Language,
 * with Spanish as the fallback for missing or unsupported languages.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LocalizationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void unknownPathAnswersInEnglish() throws Exception {
        mockMvc.perform(get("/api/this-path-does-not-exist")
                        .header("Accept-Language", "en-US,en;q=0.9"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Content-Language", "en"))
                .andExpect(jsonPath("$.error").value("Resource not found."));
    }

    @Test
    void unknownPathAnswersInSpanish() throws Exception {
        mockMvc.perform(get("/api/this-path-does-not-exist")
                        .header("Accept-Language", "es-ES,es;q=0.9"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Content-Language", "es"))
                .andExpect(jsonPath("$.error").value("Recurso no encontrado."));
    }

    @Test
    void unsupportedLanguageFallsBackToSpanish() throws Exception {
        mockMvc.perform(get("/api/this-path-does-not-exist")
                        .header("Accept-Language", "fr-FR,fr;q=0.9"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Content-Language", "es"))
                .andExpect(jsonPath("$.error").value("Recurso no encontrado."));
    }

    @Test
    void validationMessagesFollowEnglish() throws Exception {
        mockMvc.perform(post("/api/games")
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Content-Language", "en"))
                .andExpect(jsonPath("$.name").value("The exchange name is required."))
                .andExpect(jsonPath("$.adminPassword").value("The organizer password is required."));
    }

    @Test
    void validationMessagesFollowSpanish() throws Exception {
        mockMvc.perform(post("/api/games")
                        .header("Accept-Language", "es")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Content-Language", "es"))
                .andExpect(jsonPath("$.name").value("El nombre del intercambio es obligatorio."))
                .andExpect(jsonPath("$.adminPassword").value("La contraseña del organizador es obligatoria."));
    }

    @Test
    void missingGameAnswersInEnglish() throws Exception {
        mockMvc.perform(get("/api/games/ZZZZZZZZ/participants")
                        .header("Accept-Language", "en"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Content-Language", "en"))
                .andExpect(jsonPath("$.error").value("Game not found."));
    }
}
