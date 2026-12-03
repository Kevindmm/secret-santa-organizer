package com.kdmm.secretsanta;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Covers the password reset endpoints at the HTTP layer. The service tests
 * cover the token lifecycle; these checks guard the status codes and the
 * anti-enumeration contract.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PasswordResetEndpointTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void resetRequestIsAcceptedEvenForAnUnknownGame() throws Exception {
        mockMvc.perform(post("/api/games/ZZZZZZZZ/password-reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"owner@test.com\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));
    }

    @Test
    void resetRequestValidatesTheEmailAddress() throws Exception {
        mockMvc.perform(post("/api/games/ZZZZZZZZ/password-reset")
                        .header("Accept-Language", "es")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Content-Language", "es"))
                .andExpect(jsonPath("$.email").exists());
    }

    @Test
    void resetConfirmRejectsAnInvalidToken() throws Exception {
        mockMvc.perform(post("/api/password-reset/confirm")
                        .header("Accept-Language", "es")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"missing-token\",\"newPassword\":\"nueva-clave\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Content-Language", "es"))
                .andExpect(jsonPath("$.error")
                        .value("El enlace para cambiar la contraseña no es válido o ha caducado."));
    }
}
