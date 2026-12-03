package com.kdmm.secretsanta.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.kdmm.secretsanta.model.Game;
import com.kdmm.secretsanta.model.Participant;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final EmailService emailService =
            new EmailService(objectMapper, "test-api-key", "from@test.com", "Secret Santa");

    @Test
    void buildEmailJson_producesValidJsonAndEscapesUserContent() throws Exception {
        Participant giver = participant(1L, "Ana \"La Jefa\"\nBcc: evil@test.com", "ana@test.com");
        Participant receiver = participant(2L, "Bruno <script>alert('x')</script>", "bruno@test.com");
        receiver.setWishList("Quiero \"un libro\"\n<script>alert('x')</script>");

        Game game = new Game("ABC12345");
        game.setMaxPrice(new BigDecimal("50"));
        game.setExchangeDate(LocalDate.of(2026, 12, 24));

        String json = emailService.buildEmailJson(giver, receiver, game);
        JsonNode payload = objectMapper.readTree(json);

        // A JSON parser can read the payload even with quotes, newlines and HTML in names.
        assertEquals("ana@test.com", payload.path("to").get(0).path("email").asText());
        assertEquals("from@test.com", payload.path("sender").path("email").asText());
        assertEquals("Secret Santa", payload.path("sender").path("name").asText());
        assertFalse(json.contains("test-api-key"), "The API key must never be part of the payload");

        String recipientName = payload.path("to").get(0).path("name").asText();
        assertFalse(recipientName.contains("\n"), "Names must not contain header-breaking newlines");
        assertTrue(recipientName.contains("Bcc: evil@test.com"));

        String html = payload.path("htmlContent").asText();
        assertTrue(html.contains("&lt;script&gt;"));
        assertTrue(html.contains("&quot;un libro&quot;"));
        assertTrue(html.contains("&quot;La Jefa&quot;"));
        assertFalse(html.contains("<script>alert"), "HTML must be escaped inside the email");

        String text = payload.path("textContent").asText();
        assertTrue(text.contains("Bruno <script>alert('x')</script>"));
    }

    @Test
    void buildEmailJson_usesFallbackWhenWishListIsEmpty() throws Exception {
        Participant giver = participant(1L, "Ana", "ana@test.com");
        Participant receiver = participant(2L, "Bruno", "bruno@test.com");
        receiver.setWishList("   ");

        Game game = new Game("ABC12345");
        game.setMaxPrice(new BigDecimal("0"));
        game.setExchangeDate(LocalDate.of(2026, 12, 24));

        JsonNode payload = objectMapper.readTree(
                emailService.buildEmailJson(giver, receiver, game));

        assertTrue(payload.path("textContent").asText()
                .contains("No ha compartido lista de deseos"));
        assertTrue(payload.path("htmlContent").asText()
                .contains("No ha compartido lista de deseos"));
    }

    @Test
    void buildEmailJson_preservesWishListLineBreaksAndOmitsMissingDetails() throws Exception {
        Participant giver = participant(1L, "Ana", "ana@test.com");
        Participant receiver = participant(2L, "Bruno", "bruno@test.com");
        receiver.setWishList("Un libro\nUna taza");

        Game game = new Game("ABC12345");
        game.setName("Oficina 2026");

        JsonNode payload = objectMapper.readTree(
                emailService.buildEmailJson(giver, receiver, game));

        String html = payload.path("htmlContent").asText();
        String text = payload.path("textContent").asText();

        assertTrue(html.contains("Un libro<br>Una taza"), "Newlines must render as line breaks");
        assertTrue(html.contains("Oficina 2026"), "The game name must be part of the email");
        assertFalse(html.contains("null"), "Missing budget or date must not render as null");
        assertFalse(text.contains("null"));
        assertFalse(text.contains("PRESUPUESTO"), "The budget row is omitted when it is not set");
    }

    @Test
    void buildEmailJson_escapesTheGameName() throws Exception {
        Participant giver = participant(1L, "Ana", "ana@test.com");
        Participant receiver = participant(2L, "Bruno", "bruno@test.com");

        Game game = new Game("ABC12345");
        game.setName("<b>Navidad</b>");

        JsonNode payload = objectMapper.readTree(
                emailService.buildEmailJson(giver, receiver, game));

        String html = payload.path("htmlContent").asText();
        assertTrue(html.contains("&lt;b&gt;Navidad&lt;/b&gt;"));
        assertFalse(html.contains("<b>Navidad</b>"));
    }

    @Test
    void buildEmailJson_usesTheExchangeYearInSubjectAndHeader() throws Exception {
        Participant giver = participant(1L, "Ana", "ana@test.com");
        Participant receiver = participant(2L, "Bruno", "bruno@test.com");

        Game game = new Game("ABC12345");
        game.setExchangeDate(LocalDate.of(2027, 12, 24));

        JsonNode payload = objectMapper.readTree(
                emailService.buildEmailJson(giver, receiver, game));

        String subject = payload.path("subject").asText();
        String html = payload.path("htmlContent").asText();

        assertTrue(subject.contains("2027"), "The subject must show the exchange year");
        assertTrue(html.contains("Tu amigo invisible"), "The header must keep the title");
        assertTrue(html.contains("2027"), "The header must show the exchange year");
        assertTrue(html.contains("24 de diciembre de 2027"));
    }

    @Test
    void buildEmailJson_usesTheGiversPreferredLanguage() throws Exception {
        Participant giver = participant(1L, "Ana", "ana@test.com");
        giver.setPreferredLanguage("en");
        Participant receiver = participant(2L, "Bruno", "bruno@test.com");

        Game game = new Game("ABC12345");
        game.setExchangeDate(LocalDate.of(2026, 12, 24));

        JsonNode payload = objectMapper.readTree(
                emailService.buildEmailJson(giver, receiver, game));

        String html = payload.path("htmlContent").asText();
        String text = payload.path("textContent").asText();

        assertTrue(html.contains("<html lang=\"en\">"));
        assertTrue(html.contains("Your assigned person"));
        assertTrue(html.contains("24 December 2026"));
        assertFalse(html.contains("Tu persona asignada"));
        assertTrue(text.contains("The draw is done"));
        assertTrue(payload.path("subject").asText().contains("Your Secret Santa"));
    }

    @Test
    void sendAssignment_doesNotCallBrevoWhenSenderIsMissing() {
        EmailService withoutSender =
                new EmailService(objectMapper, "test-api-key", "   ", "Secret Santa");
        Participant giver = participant(1L, "Ana", "ana@test.com");
        Participant receiver = participant(2L, "Bruno", "bruno@test.com");

        assertFalse(withoutSender.sendAssignment(giver, receiver, new Game("ABC12345")).join());
    }

    @Test
    void sendAssignment_doesNotCallBrevoWhenApiKeyIsAnSmtpKey() {
        EmailService smtpKey = new EmailService(
                objectMapper, "xsmtpsib-not-an-api-key", "from@test.com", "Secret Santa");
        Participant giver = participant(1L, "Ana", "ana@test.com");
        Participant receiver = participant(2L, "Bruno", "bruno@test.com");

        assertFalse(smtpKey.sendAssignment(giver, receiver, new Game("ABC12345")).join());
    }

    @Test
    void sendAssignment_doesNotCallBrevoWhenRecipientIsInvalid() {
        Participant giver = participant(1L, "Ana", "not-an-email");
        Participant receiver = participant(2L, "Bruno", "bruno@test.com");

        assertFalse(emailService.sendAssignment(giver, receiver, new Game("ABC12345")).join());
    }

    @Test
    void buildEmailJson_trimsTheSenderAddress() throws Exception {
        EmailService paddedSender =
                new EmailService(objectMapper, "test-api-key", "  from@test.com \n", "Secret Santa");

        Participant giver = participant(1L, "Ana", "ana@test.com");
        Participant receiver = participant(2L, "Bruno", "bruno@test.com");

        JsonNode payload = objectMapper.readTree(
                paddedSender.buildEmailJson(giver, receiver, new Game("ABC12345")));

        assertEquals("from@test.com", payload.path("sender").path("email").asText());
    }

    @Test
    void buildConfirmationEmailJson_escapesUserContentAndIncludesTheLink() throws Exception {
        String json = emailService.buildConfirmationEmailJson(
                "Ana <script>alert('x')</script>\nBcc: evil@test.com",
                "ana@test.com",
                "<b>Navidad</b>",
                "https://app.test/confirmar?token=abc_DEF-123",
                "es");
        JsonNode payload = objectMapper.readTree(json);

        assertEquals("ana@test.com", payload.path("to").get(0).path("email").asText());
        assertFalse(payload.path("to").get(0).path("name").asText().contains("\n"),
                "Names must not contain header-breaking newlines");
        assertFalse(json.contains("test-api-key"), "The API key must never be part of the payload");

        String html = payload.path("htmlContent").asText();
        String text = payload.path("textContent").asText();

        assertTrue(html.contains("&lt;script&gt;"));
        assertFalse(html.contains("<script>alert"), "HTML must be escaped inside the email");
        assertTrue(html.contains("&lt;b&gt;Navidad&lt;/b&gt;"));
        assertTrue(html.contains("href=\"https://app.test/confirmar?token=abc_DEF-123\""));
        assertTrue(text.contains("https://app.test/confirmar?token=abc_DEF-123"));
        assertTrue(payload.path("subject").asText().contains("Navidad"));
    }

    @Test
    void buildConfirmationEmailJson_encodesTemplateBracesInUserContent() throws Exception {
        JsonNode payload = objectMapper.readTree(emailService.buildConfirmationEmailJson(
                "{{URL}}", "ana@test.com", "{{FOOTER}}",
                "https://app.test/confirmar?token=abc", "es"));

        String html = payload.path("htmlContent").asText();
        assertTrue(html.contains("&#123;&#123;URL&#125;&#125;"),
                "Braces in a name must not be replaced as template placeholders");
        assertFalse(html.contains("{{URL}}"), "No raw placeholder may survive");
        assertFalse(html.contains("{{FOOTER}}"), "No raw placeholder may survive");
    }

    @Test
    void buildConfirmationEmailJson_usesTheRequestedLanguage() throws Exception {
        JsonNode payload = objectMapper.readTree(emailService.buildConfirmationEmailJson(
                "Ana", "ana@test.com", "Navidad",
                "https://app.test/confirmar?token=abc", "en"));

        String html = payload.path("htmlContent").asText();

        assertTrue(html.contains("<html lang=\"en\">"));
        assertTrue(html.contains("Confirm your spot"));
        assertFalse(html.contains("Confirma tu plaza"));
        assertTrue(payload.path("subject").asText().contains("Confirm your spot"));
    }

    @Test
    void buildConfirmationEmailJson_rejectsNonHttpLinks() {
        assertThrows(IllegalArgumentException.class, () -> emailService.buildConfirmationEmailJson(
                "Ana", "ana@test.com", "Navidad", "javascript:alert(1)", "es"));
    }

    @Test
    void buildPasswordResetEmailJson_escapesGameAndUsesSpanishCopy() throws Exception {
        JsonNode payload = objectMapper.readTree(emailService.buildPasswordResetEmailJson(
                "<b>Navidad</b>", "owner@test.com",
                "https://app.test/recuperar?token=abc_DEF-123", "es"));

        String html = payload.path("htmlContent").asText();

        assertEquals("owner@test.com", payload.path("to").get(0).path("email").asText());
        assertFalse(payload.path("to").get(0).has("name"),
                "An owner without a display name must not send an empty name");
        assertTrue(html.contains("&lt;b&gt;Navidad&lt;/b&gt;"));
        assertTrue(html.contains("href=\"https://app.test/recuperar?token=abc_DEF-123\""));
        assertTrue(html.contains("<html lang=\"es\">"));
        assertTrue(html.contains("Cambia tu contrase\u00F1a"));
        assertTrue(payload.path("subject").asText().contains("Navidad"));
    }

    @Test
    void buildPasswordResetEmailJson_usesEnglishCopy() throws Exception {
        JsonNode payload = objectMapper.readTree(emailService.buildPasswordResetEmailJson(
                "Navidad", "owner@test.com",
                "https://app.test/recuperar?token=abc", "en"));

        String html = payload.path("htmlContent").asText();

        assertTrue(html.contains("<html lang=\"en\">"));
        assertTrue(html.contains("Change your password"));
        assertFalse(html.contains("Cambia tu contrase\u00F1a"));
        assertTrue(payload.path("subject").asText().contains("Change the password"));
    }

    @Test
    void buildPasswordResetEmailJson_rejectsNonHttpLinks() {
        assertThrows(IllegalArgumentException.class, () -> emailService.buildPasswordResetEmailJson(
                "Navidad", "owner@test.com", "javascript:alert(1)", "es"));
    }

    @Test
    void sendJoinConfirmation_doesNotCallBrevoWhenSenderIsMissing() {
        EmailService withoutSender =
                new EmailService(objectMapper, "test-api-key", "   ", "Secret Santa");

        assertFalse(withoutSender.sendJoinConfirmation(
                "Ana", "ana@test.com", "Navidad", "https://app.test/confirmar?token=abc", "es").join());
    }

    private static Participant participant(long id, String name, String email) {
        Participant participant = new Participant();
        participant.setId(id);
        participant.setName(name);
        participant.setEmail(email);
        return participant;
    }
}
