package com.kdmm.secretsanta.service;

import jakarta.annotation.PostConstruct;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.kdmm.secretsanta.model.Game;
import com.kdmm.secretsanta.model.Participant;
import com.kdmm.secretsanta.util.EmailMasker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final String BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";
    /**
     * With a 0.1 CPU instance, launching one TLS handshake per participant in
     * parallel starves the process and spikes memory. A small pool keeps the
     * draw responsive while still sending several emails at once.
     */
    private static final int MAX_CONCURRENT_EMAILS = 4;
    private static final DateTimeFormatter SPANISH_DATE =
            DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-ES"));
    private static final DateTimeFormatter ENGLISH_DATE =
            DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String brevoApiKey;
    private final String fromAddress;
    private final String senderName;
    /** Human-readable reason why emails cannot be sent, or {@code null} when configured. */
    private final String unavailableReason;

    public EmailService(ObjectMapper objectMapper,
                        @Value("${brevo.api.key:}") String brevoApiKey,
                        @Value("${app.email.sender:}") String fromAddress,
                        @Value("${app.email.sender-name:Secret Santa Organizer}") String senderName) {
        this.objectMapper = objectMapper;
        this.brevoApiKey = trimToNull(brevoApiKey);
        this.fromAddress = trimToNull(fromAddress);
        this.senderName = trimToNull(senderName) == null ? "Secret Santa Organizer" : senderName.trim();
        this.unavailableReason = resolveUnavailableReason(this.brevoApiKey, this.fromAddress);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .executor(Executors.newFixedThreadPool(MAX_CONCURRENT_EMAILS, runnable -> {
                    Thread thread = new Thread(runnable, "brevo-http");
                    thread.setDaemon(true);
                    return thread;
                }))
                .build();
    }

    /**
     * Logs the email configuration once at startup. A missing MAIL_FROM with a
     * working API key is a deployment error and must be visible in the logs
     * before a draw is attempted.
     */
    @PostConstruct
    void logConfiguration() {
        log.info("Email provider: Brevo HTTP API ({})", BREVO_API_URL);
        if (unavailableReason == null) {
            log.info("Email delivery enabled. sender={}, senderName='{}'",
                    EmailMasker.mask(fromAddress), senderName);
        } else if (brevoApiKey == null) {
            log.info("Email delivery disabled: {}. Emails are simulated.", unavailableReason);
        } else {
            log.error("Email delivery misconfigured: {}. Assignment emails will not be sent.",
                    unavailableReason);
        }
    }

    private static String resolveUnavailableReason(String apiKey, String sender) {
        if (apiKey == null) {
            return "BREVO_API_KEY is not set";
        }
        // SMTP keys are a different credential and are rejected by the HTTP API.
        // Only the prefix is inspected; the key itself is never logged.
        if (apiKey.startsWith("xsmtpsib-")) {
            return "BREVO_API_KEY is a Brevo SMTP key; the HTTP API needs an API v3 key (xkeysib-)";
        }
        if (sender == null) {
            return "MAIL_FROM is not set";
        }
        if (!isValidEmail(sender)) {
            return "MAIL_FROM is not a valid email address";
        }
        return null;
    }

    /**
     * Sends the assignment to the giver.
     *
     * @return a future that completes with {@code true} when Brevo accepted the
     *         message and {@code false} when it was skipped or rejected. Skipped
     *         cases complete immediately, so callers can collect every request
     *         and report the real outcome instead of assuming success.
     */
    public CompletableFuture<Boolean> sendAssignment(Participant giver, Participant receiver, Game game) {
        String maskedGiver = EmailMasker.mask(giver.getEmail());

        if (unavailableReason != null) {
            if (brevoApiKey == null) {
                log.info("SIMULATED EMAIL To: {}, Giver: {}, Receiver: {}",
                        maskedGiver, giver.getName(), receiver.getName());
            } else {
                log.warn("Assignment email not sent to {}: {}", maskedGiver, unavailableReason);
            }
            return CompletableFuture.completedFuture(false);
        }

        if (!isValidEmail(giver.getEmail())) {
            log.error("Skipping assignment email: invalid recipient address for {}.", maskedGiver);
            return CompletableFuture.completedFuture(false);
        }

        String gameCode = game.getId() == null ? "unknown" : game.getId();
        log.info("Sending assignment email: game={}, recipient={}, sender={}",
                gameCode, maskedGiver, EmailMasker.mask(fromAddress));

        long startedAt = System.nanoTime();

        try {
            String jsonBody = buildEmailJson(giver, receiver, game);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BREVO_API_URL))
                    .header("accept", "application/json")
                    .header("api-key", brevoApiKey)
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .timeout(Duration.ofSeconds(30))
                    .build();

            return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(response -> {
                        long durationMs = elapsedMillis(startedAt);
                        if (response.statusCode() >= 200 && response.statusCode() < 300) {
                            // Brevo answers with the id of the queued message, which
                            // can be searched in the Brevo dashboard.
                            log.info("Brevo accepted assignment email: game={}, recipient={}, "
                                            + "httpStatus={}, messageId={}, durationMs={}",
                                    gameCode, maskedGiver, response.statusCode(),
                                    messageId(response.body()), durationMs);
                            return true;
                        }
                        // Never log the response body: it may contain recipient data.
                        log.error("Brevo rejected assignment email: game={}, recipient={}, "
                                        + "httpStatus={}, durationMs={}. {}",
                                gameCode, maskedGiver, response.statusCode(), durationMs,
                                brevoHint(response.statusCode()));
                        return false;
                    })
                    .exceptionally(e -> {
                        log.error("Assignment email failed: game={}, recipient={}, durationMs={}, error={}",
                                gameCode, maskedGiver, elapsedMillis(startedAt), e.getMessage());
                        return false;
                    });

        } catch (Exception e) {
            log.error("Assignment email could not be built or queued: game={}, recipient={}, "
                            + "durationMs={}, error={}",
                    gameCode, maskedGiver, elapsedMillis(startedAt), e.getMessage());
            return CompletableFuture.completedFuture(false);
        }
    }

    /**
     * Sends the double opt-in link. The participant does not enter the draw
     * until that link is opened.
     *
     * @return a future that completes with {@code true} when Brevo accepted the
     *         message and {@code false} when it was skipped or rejected.
     */
    public CompletableFuture<Boolean> sendJoinConfirmation(String recipientName,
                                                           String recipientEmail,
                                                           String gameName,
                                                           String confirmationUrl,
                                                           String language) {
        String maskedRecipient = EmailMasker.mask(recipientEmail);

        if (unavailableReason != null) {
            if (brevoApiKey == null) {
                log.info("SIMULATED CONFIRMATION EMAIL To: {}, Game: {}", maskedRecipient, gameName);
            } else {
                log.warn("Confirmation email not sent to {}: {}", maskedRecipient, unavailableReason);
            }
            return CompletableFuture.completedFuture(false);
        }

        if (!isValidEmail(recipientEmail)) {
            log.error("Skipping confirmation email: invalid recipient address for {}.",
                    maskedRecipient);
            return CompletableFuture.completedFuture(false);
        }

        log.info("Sending confirmation email: recipient={}, sender={}",
                maskedRecipient, EmailMasker.mask(fromAddress));

        long startedAt = System.nanoTime();

        try {
            String jsonBody = buildConfirmationEmailJson(
                    recipientName, recipientEmail, gameName, confirmationUrl, language);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BREVO_API_URL))
                    .header("accept", "application/json")
                    .header("api-key", brevoApiKey)
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .timeout(Duration.ofSeconds(30))
                    .build();

            return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(response -> {
                        long durationMs = elapsedMillis(startedAt);
                        if (response.statusCode() >= 200 && response.statusCode() < 300) {
                            log.info("Brevo accepted confirmation email: recipient={}, "
                                            + "httpStatus={}, messageId={}, durationMs={}",
                                    maskedRecipient, response.statusCode(),
                                    messageId(response.body()), durationMs);
                            return true;
                        }
                        log.error("Brevo rejected confirmation email: recipient={}, "
                                        + "httpStatus={}, durationMs={}. {}",
                                maskedRecipient, response.statusCode(), durationMs,
                                brevoHint(response.statusCode()));
                        return false;
                    })
                    .exceptionally(e -> {
                        log.error("Confirmation email failed: recipient={}, durationMs={}, error={}",
                                maskedRecipient, elapsedMillis(startedAt), e.getMessage());
                        return false;
                    });

        } catch (Exception e) {
            log.error("Confirmation email could not be built or queued: recipient={}, "
                            + "durationMs={}, error={}",
                    maskedRecipient, elapsedMillis(startedAt), e.getMessage());
            return CompletableFuture.completedFuture(false);
        }
    }

    /**
     * Sends the owner-only password reset link. Callers do not wait for the
     * future, so a slow mail provider does not delay the API response.
     */
    public CompletableFuture<Boolean> sendPasswordReset(String gameName,
                                                        String recipientEmail,
                                                        String resetUrl,
                                                        String language) {
        String maskedRecipient = EmailMasker.mask(recipientEmail);

        if (unavailableReason != null) {
            if (brevoApiKey == null) {
                log.info("SIMULATED PASSWORD RESET EMAIL To: {}, Game: {}",
                        maskedRecipient, gameName);
            } else {
                log.warn("Password reset email not sent to {}: {}",
                        maskedRecipient, unavailableReason);
            }
            return CompletableFuture.completedFuture(false);
        }

        if (!isValidEmail(recipientEmail)) {
            log.error("Skipping password reset email: invalid recipient address for {}.",
                    maskedRecipient);
            return CompletableFuture.completedFuture(false);
        }

        log.info("Sending password reset email: recipient={}, sender={}",
                maskedRecipient, EmailMasker.mask(fromAddress));

        long startedAt = System.nanoTime();

        try {
            String jsonBody = buildPasswordResetEmailJson(
                    gameName, recipientEmail, resetUrl, language);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BREVO_API_URL))
                    .header("accept", "application/json")
                    .header("api-key", brevoApiKey)
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .timeout(Duration.ofSeconds(30))
                    .build();

            return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(response -> {
                        long durationMs = elapsedMillis(startedAt);
                        if (response.statusCode() >= 200 && response.statusCode() < 300) {
                            log.info("Brevo accepted password reset email: recipient={}, "
                                            + "httpStatus={}, messageId={}, durationMs={}",
                                    maskedRecipient, response.statusCode(),
                                    messageId(response.body()), durationMs);
                            return true;
                        }
                        log.error("Brevo rejected password reset email: recipient={}, "
                                        + "httpStatus={}, durationMs={}. {}",
                                maskedRecipient, response.statusCode(), durationMs,
                                brevoHint(response.statusCode()));
                        return false;
                    })
                    .exceptionally(e -> {
                        log.error("Password reset email failed: recipient={}, durationMs={}, error={}",
                                maskedRecipient, elapsedMillis(startedAt), e.getMessage());
                        return false;
                    });

        } catch (Exception e) {
            log.error("Password reset email could not be built or queued: recipient={}, "
                            + "durationMs={}, error={}",
                    maskedRecipient, elapsedMillis(startedAt), e.getMessage());
            return CompletableFuture.completedFuture(false);
        }
    }

    /**
     * Reads the id of the queued message. Brevo returns {@code {"messageId":...}}.
     * Only the id is used; the response body is never logged as a whole.
     */
    private String messageId(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return "unknown";
        }
        try {
            JsonNode payload = objectMapper.readTree(responseBody);
            JsonNode id = payload.get("messageId");
            return id == null || id.isNull() ? "unknown" : id.asText();
        } catch (Exception e) {
            return "unknown";
        }
    }

    private static long elapsedMillis(long startedAtNanos) {
        return (System.nanoTime() - startedAtNanos) / 1_000_000;
    }

    private static String brevoHint(int statusCode) {
        return switch (statusCode) {
            case 400 -> "Check that MAIL_FROM is a verified sender in Brevo.";
            case 401, 403 -> "Check that BREVO_API_KEY is a valid v3 API key.";
            case 429 -> "Brevo rate limit reached.";
            default -> "Unexpected response from Brevo.";
        };
    }

    // Package-private so the payload (escaping) can be unit tested.
    String buildConfirmationEmailJson(String recipientName,
                                      String recipientEmail,
                                      String gameName,
                                      String confirmationUrl,
                                      String language) throws JacksonException {
        EmailCopy copy = EmailCopy.forLanguage(language);
        String plainName = singleLine(recipientName);
        String plainGameName = singleLine(gameName);
        String url = requireHttpUrl(confirmationUrl);

        String greetingPlain = plainName.isEmpty()
                ? copy.greetingNoName() : copy.greetingWithName().formatted(plainName);
        String gamePhrase = plainGameName.isEmpty()
                ? copy.noGamePhrase()
                : "\"" + plainGameName + "\"";
        String bodyPlain = copy.confirmationBody().formatted(gamePhrase);
        String footerPlain = copy.confirmationFooter();

        // User content is escaped before it enters the template. Braces are also
        // encoded so a name such as "{{URL}}" cannot break the placeholders.
        String safeGreeting = escapeForTemplate(greetingPlain);
        String safeBody = escapeForTemplate(bodyPlain);
        String safeFooter = escapeForTemplate(footerPlain);
        String safeUrl = escapeForTemplate(url);

        String htmlContent = """
                <!DOCTYPE html>
                <html lang="{{LANG}}">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1">
                    <meta name="x-apple-disable-message-reformatting">
                    <meta name="color-scheme" content="light">
                    <meta name="supported-color-schemes" content="light">
                    <title>{{TITLE}}</title>
                </head>
                <body style="margin:0;padding:0;background-color:#f3eee4;">
                    <div style="display:none;max-height:0;overflow:hidden;mso-hide:all;font-size:1px;line-height:1px;color:#f3eee4;">
                        {{PREHEADER}}
                    </div>
                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background-color:#f3eee4;">
                        <tr>
                            <td align="center" style="padding:32px 12px 38px 12px;">
                                <table role="presentation" width="600" cellpadding="0" cellspacing="0" border="0" style="width:100%;max-width:600px;background-color:#fffdf8;border:1px solid #e5dccb;border-radius:16px;overflow:hidden;">
                                    <tr>
                                        <td style="height:6px;background-color:#b83c38;background-image:linear-gradient(90deg,#b83c38 0%,#d9b96a 50%,#14492f 100%);font-size:0;line-height:0;">&nbsp;</td>
                                    </tr>
                                    <tr>
                                        <td bgcolor="#123f2a" style="background-color:#123f2a;background-image:linear-gradient(135deg,#123f2a 0%,#1c5c3d 100%);padding:32px 30px;">
                                            <p style="margin:0;font-family:Arial,Helvetica,sans-serif;font-size:10px;font-weight:bold;letter-spacing:3px;text-transform:uppercase;color:#e9cb7b;">Secret Santa Organizer</p>
                                            <h1 style="margin:12px 0 0;font-family:Georgia,'Times New Roman',serif;font-size:30px;line-height:1.22;color:#ffffff;">{{HEADING}}</h1>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding:30px 30px 8px 30px;font-family:Arial,Helvetica,sans-serif;">
                                            <p style="margin:0 0 14px;font-size:18px;line-height:1.5;font-weight:bold;color:#1b2a22;">{{GREETING}}</p>
                                            <p style="margin:0 0 24px;font-size:15px;line-height:1.65;color:#5b6b62;">{{BODY}}</p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td align="center" style="padding:0 30px 10px 30px;">
                                            <table role="presentation" cellpadding="0" cellspacing="0" border="0">
                                                <tr>
                                                    <td bgcolor="#b83c38" style="border-radius:10px;">
                                                        <a href="{{URL}}" style="display:inline-block;padding:15px 28px;font-family:Arial,Helvetica,sans-serif;font-size:15px;font-weight:bold;color:#ffffff;text-decoration:none;">{{BUTTON}}</a>
                                                    </td>
                                                </tr>
                                            </table>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding:16px 30px 30px 30px;font-family:Arial,Helvetica,sans-serif;">
                                            <p style="margin:0 0 6px;font-size:12px;line-height:1.6;color:#7f9187;">{{LINK_HINT}}</p>
                                            <p style="margin:0 0 20px;font-size:12px;line-height:1.6;word-break:break-all;"><a href="{{URL}}" style="color:#1c5c3d;">{{URL}}</a></p>
                                            <p style="margin:0;padding-top:16px;border-top:1px solid #e8e0d2;font-size:12px;line-height:1.6;color:#6b7f74;">{{FOOTER}}</p>
                                        </td>
                                    </tr>
                                </table>
                                <p style="margin:18px 0 0;font-family:Arial,Helvetica,sans-serif;font-size:11px;line-height:1.6;color:#7f9187;text-align:center;">{{CARD_FOOTER}}</p>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.replace("{{LANG}}", copy.language())
                .replace("{{TITLE}}", copy.confirmationHtmlTitle())
                .replace("{{PREHEADER}}", copy.confirmationPreheader())
                .replace("{{HEADING}}", copy.confirmationHeading())
                .replace("{{BUTTON}}", copy.confirmationButton())
                .replace("{{LINK_HINT}}", copy.confirmationLinkHint())
                .replace("{{CARD_FOOTER}}", copy.confirmationCardFooter())
                .replace("{{GREETING}}", safeGreeting)
                .replace("{{BODY}}", safeBody)
                .replace("{{FOOTER}}", safeFooter)
                .replace("{{URL}}", safeUrl);

        String text = greetingPlain + "\n\n"
                + bodyPlain + "\n\n"
                + copy.confirmationTextAction() + "\n\n"
                + url + "\n\n"
                + footerPlain;

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sender", Map.of(
                "email", fromAddress == null ? "" : fromAddress,
                "name", singleLine(senderName).isEmpty()
                        ? "Secret Santa Organizer" : singleLine(senderName)));
        payload.put("to", List.of(Map.of(
                "email", recipientEmail == null ? "" : recipientEmail,
                "name", plainName)));
        payload.put("subject", plainGameName.isEmpty()
                ? copy.confirmationSubjectNoGame()
                : copy.confirmationSubjectWithGame().formatted(plainGameName));
        payload.put("htmlContent", htmlContent);
        payload.put("textContent", text);

        return objectMapper.writeValueAsString(payload);
    }

    // Package-private so the payload (escaping) can be unit tested.
    String buildPasswordResetEmailJson(String gameName,
                                       String recipientEmail,
                                       String resetUrl,
                                       String language) throws JacksonException {
        EmailCopy copy = EmailCopy.forLanguage(language);
        String plainGameName = singleLine(gameName);
        String url = requireHttpUrl(resetUrl);
        String greetingPlain = copy.greetingNoName();
        String gamePhrase = plainGameName.isEmpty()
                ? copy.noGamePhrase()
                : "\"" + plainGameName + "\"";
        String bodyPlain = copy.resetBody().formatted(gamePhrase);
        String footerPlain = copy.resetFooter();

        String safeGreeting = escapeForTemplate(greetingPlain);
        String safeBody = escapeForTemplate(bodyPlain);
        String safeFooter = escapeForTemplate(footerPlain);
        String safeUrl = escapeForTemplate(url);

        String htmlContent = """
                <!DOCTYPE html>
                <html lang="{{LANG}}">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1">
                    <meta name="x-apple-disable-message-reformatting">
                    <meta name="color-scheme" content="light">
                    <meta name="supported-color-schemes" content="light">
                    <title>{{TITLE}}</title>
                </head>
                <body style="margin:0;padding:0;background-color:#f3eee4;">
                    <div style="display:none;max-height:0;overflow:hidden;mso-hide:all;font-size:1px;line-height:1px;color:#f3eee4;">
                        {{PREHEADER}}
                    </div>
                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background-color:#f3eee4;">
                        <tr>
                            <td align="center" style="padding:32px 12px 38px 12px;">
                                <table role="presentation" width="600" cellpadding="0" cellspacing="0" border="0" style="width:100%;max-width:600px;background-color:#fffdf8;border:1px solid #e5dccb;border-radius:16px;overflow:hidden;">
                                    <tr>
                                        <td style="height:6px;background-color:#b83c38;background-image:linear-gradient(90deg,#b83c38 0%,#d9b96a 50%,#14492f 100%);font-size:0;line-height:0;">&nbsp;</td>
                                    </tr>
                                    <tr>
                                        <td bgcolor="#123f2a" style="background-color:#123f2a;background-image:linear-gradient(135deg,#123f2a 0%,#1c5c3d 100%);padding:32px 30px;">
                                            <p style="margin:0;font-family:Arial,Helvetica,sans-serif;font-size:10px;font-weight:bold;letter-spacing:3px;text-transform:uppercase;color:#e9cb7b;">Secret Santa Organizer</p>
                                            <h1 style="margin:12px 0 0;font-family:Georgia,'Times New Roman',serif;font-size:30px;line-height:1.22;color:#ffffff;">{{HEADING}}</h1>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding:30px 30px 8px 30px;font-family:Arial,Helvetica,sans-serif;">
                                            <p style="margin:0 0 14px;font-size:18px;line-height:1.5;font-weight:bold;color:#1b2a22;">{{GREETING}}</p>
                                            <p style="margin:0 0 24px;font-size:15px;line-height:1.65;color:#5b6b62;">{{BODY}}</p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td align="center" style="padding:0 30px 10px 30px;">
                                            <table role="presentation" cellpadding="0" cellspacing="0" border="0">
                                                <tr>
                                                    <td bgcolor="#b83c38" style="border-radius:10px;">
                                                        <a href="{{URL}}" style="display:inline-block;padding:15px 28px;font-family:Arial,Helvetica,sans-serif;font-size:15px;font-weight:bold;color:#ffffff;text-decoration:none;">{{BUTTON}}</a>
                                                    </td>
                                                </tr>
                                            </table>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding:16px 30px 30px 30px;font-family:Arial,Helvetica,sans-serif;">
                                            <p style="margin:0 0 6px;font-size:12px;line-height:1.6;color:#7f9187;">{{LINK_HINT}}</p>
                                            <p style="margin:0 0 20px;font-size:12px;line-height:1.6;word-break:break-all;"><a href="{{URL}}" style="color:#1c5c3d;">{{URL}}</a></p>
                                            <p style="margin:0;padding-top:16px;border-top:1px solid #e8e0d2;font-size:12px;line-height:1.6;color:#6b7f74;">{{FOOTER}}</p>
                                        </td>
                                    </tr>
                                </table>
                                <p style="margin:18px 0 0;font-family:Arial,Helvetica,sans-serif;font-size:11px;line-height:1.6;color:#7f9187;text-align:center;">{{CARD_FOOTER}}</p>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.replace("{{LANG}}", copy.language())
                .replace("{{TITLE}}", copy.resetHtmlTitle())
                .replace("{{PREHEADER}}", copy.resetPreheader())
                .replace("{{HEADING}}", copy.resetHeading())
                .replace("{{BUTTON}}", copy.resetButton())
                .replace("{{LINK_HINT}}", copy.resetLinkHint())
                .replace("{{CARD_FOOTER}}", copy.resetCardFooter())
                .replace("{{GREETING}}", safeGreeting)
                .replace("{{BODY}}", safeBody)
                .replace("{{FOOTER}}", safeFooter)
                .replace("{{URL}}", safeUrl);

        String text = greetingPlain + "\n\n"
                + bodyPlain + "\n\n"
                + copy.resetTextAction() + "\n\n"
                + url + "\n\n"
                + footerPlain;

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sender", Map.of(
                "email", fromAddress == null ? "" : fromAddress,
                "name", singleLine(senderName).isEmpty()
                        ? "Secret Santa Organizer" : singleLine(senderName)));
        // The owner has no display name. Omit the optional field instead of
        // sending an empty string: Brevo rejects some payloads with `name: ""`,
        // while the draw and confirmation emails always send a real name.
        Map<String, Object> recipient = new LinkedHashMap<>();
        recipient.put("email", recipientEmail == null ? "" : recipientEmail);
        payload.put("to", List.of(recipient));
        payload.put("subject", plainGameName.isEmpty()
                ? copy.resetSubjectNoGame()
                : copy.resetSubjectWithGame().formatted(plainGameName));
        payload.put("htmlContent", htmlContent);
        payload.put("textContent", text);

        return objectMapper.writeValueAsString(payload);
    }

    private static String requireHttpUrl(String url) {
        String trimmed = url == null ? "" : url.trim();
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
            throw new IllegalArgumentException("Confirmation URL must use HTTP or HTTPS");
        }
        return trimmed;
    }

    private static String escapeForTemplate(String value) {
        return HtmlUtils.htmlEscape(value)
                .replace("{", "&#123;")
                .replace("}", "&#125;");
    }

    // Package-private so the payload (escaping) can be unit tested.
    String buildEmailJson(Participant giver, Participant receiver, Game game)
            throws JacksonException {
        EmailCopy copy = EmailCopy.forLanguage(giver.getPreferredLanguage());
        String wishList = receiver.getWishList() != null && !receiver.getWishList().isBlank()
                ? truncate(receiver.getWishList(), 800) : copy.wishListEmpty();

        // User-provided values are HTML-escaped before being embedded in the email.
        String plainGiverName = singleLine(giver.getName());
        String plainReceiverName = singleLine(receiver.getName());
        String plainGameName = singleLine(game.getName());

        String safeGiverName = HtmlUtils.htmlEscape(plainGiverName);
        String safeReceiverName = HtmlUtils.htmlEscape(plainReceiverName);
        String safeGameName = HtmlUtils.htmlEscape(plainGameName);
        String safeWishList = escapeMultiline(wishList);

        String price = game.getMaxPrice() == null
                ? null
                : game.getMaxPrice().stripTrailingZeros().toPlainString() + " \u20AC";
        String exchangeDate = game.getExchangeDate() == null
                ? null
                : game.getExchangeDate().format(
                        "en".equals(copy.language()) ? ENGLISH_DATE : SPANISH_DATE);
        String seasonYear = game.getExchangeDate() == null
                ? "" : " " + game.getExchangeDate().getYear();

        String greeting = safeGiverName.isEmpty()
                ? copy.greetingNoName()
                : copy.greetingWithName().formatted(safeGiverName);
        String plainGreeting = plainGiverName.isEmpty()
                ? copy.greetingNoName()
                : copy.greetingWithName().formatted(plainGiverName);

        StringBuilder details = new StringBuilder();
        if (!safeGameName.isEmpty()) {
            details.append(detailRow(copy.detailGame(), safeGameName));
        }
        details.append(detailRow(copy.detailWishList(), safeWishList));
        if (price != null) {
            details.append(detailRow(copy.detailPrice(), price));
        }
        if (exchangeDate != null) {
            details.append(detailRow(copy.detailDate(), exchangeDate));
        }

        String htmlContent = """
                <!DOCTYPE html>
                <html lang="{{LANG}}">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1">
                    <meta name="x-apple-disable-message-reformatting">
                    <meta name="color-scheme" content="light">
                    <meta name="supported-color-schemes" content="light">
                    <title>{{TITLE}}</title>
                    <style>
                        @media only screen and (max-width: 620px) {
                            .wrap { padding: 16px 10px 26px 10px !important; }
                            .px { padding-left: 20px !important; padding-right: 20px !important; }
                            .tag { padding: 20px 18px !important; }
                            .title { font-size: 26px !important; }
                            .name { font-size: 27px !important; }
                            .header { padding: 30px 20px 28px 20px !important; }
                        }
                    </style>
                </head>
                <body style="margin:0;padding:0;background-color:#f3eee4;">
                    <div style="display:none;max-height:0;overflow:hidden;mso-hide:all;font-size:1px;line-height:1px;color:#f3eee4;">
                        {{PREHEADER}}
                    </div>
                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background-color:#f3eee4;">
                        <tr>
                            <td align="center" class="wrap" style="padding:32px 12px 38px 12px;">
                                <table role="presentation" width="600" cellpadding="0" cellspacing="0" border="0" style="width:100%;max-width:600px;background-color:#fffdf8;border:1px solid #e5dccb;border-radius:16px;overflow:hidden;">
                                    <tr>
                                        <td style="height:6px;background-color:#b83c38;background-image:linear-gradient(90deg,#b83c38 0%,#d9b96a 50%,#14492f 100%);font-size:0;line-height:0;">&nbsp;</td>
                                    </tr>
                                    <tr>
                                        <td class="header" bgcolor="#123f2a" style="background-color:#123f2a;background-image:linear-gradient(135deg,#123f2a 0%,#1c5c3d 100%);padding:36px 32px 34px 32px;">
                                            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
                                                <tr>
                                                    <td style="font-family:Arial,Helvetica,sans-serif;font-size:10px;font-weight:bold;letter-spacing:3px;text-transform:uppercase;color:#e9cb7b;">Secret Santa Organizer</td>
                                                    <td align="right" style="font-size:15px;letter-spacing:5px;color:#5c9077;">\u2744 \u2744 \u2744</td>
                                                </tr>
                                                <tr>
                                                    <td colspan="2" class="title" style="padding-top:12px;font-family:Georgia,'Times New Roman',serif;font-size:32px;line-height:1.22;color:#ffffff;">{{HEADING}}<span style="color:#e9cb7b;">{{YEAR}}</span></td>
                                                </tr>
                                                <tr>
                                                    <td colspan="2" style="padding-top:20px;">
                                                        <table role="presentation" cellpadding="0" cellspacing="0" border="0">
                                                            <tr>
                                                                <td width="38" style="font-size:0;line-height:0;">
                                                                    <div style="width:34px;height:1px;background-color:#4f8266;font-size:0;line-height:0;">&#8203;</div>
                                                                </td>
                                                                <td style="padding-left:10px;font-family:Arial,Helvetica,sans-serif;font-size:12px;letter-spacing:1px;color:#a9c9b6;">{{SUBTITLE}}</td>
                                                            </tr>
                                                        </table>
                                                    </td>
                                                </tr>
                                            </table>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td class="px" style="padding:32px 32px 0 32px;font-family:Arial,Helvetica,sans-serif;">
                                            <p style="margin:0 0 10px 0;font-size:18px;line-height:1.5;font-weight:bold;color:#1b2a22;">{{GREETING}}</p>
                                            <p style="margin:0 0 26px 0;font-size:15px;line-height:1.65;color:#5b6b62;">{{INTRO}}</p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td class="px" style="padding:0 32px;">
                                            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background-color:#fff9ee;border:2px dashed #d9bd7c;border-radius:14px;">
                                                <tr>
                                                    <td class="tag" style="padding:24px 26px;">
                                                        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
                                                            <tr>
                                                                <td colspan="2" style="font-family:Arial,Helvetica,sans-serif;font-size:10px;font-weight:bold;letter-spacing:2.5px;text-transform:uppercase;color:#a4584f;padding-bottom:10px;">{{ASSIGNED_LABEL}}</td>
                                                            </tr>
                                                            <tr>
                                                                <td class="name" valign="middle" style="font-family:Georgia,'Times New Roman',serif;font-size:31px;line-height:1.25;font-weight:bold;color:#b83c38;">{{RECEIVER}}</td>
                                                                <td valign="middle" align="right" width="52" style="font-size:28px;line-height:1;">\uD83C\uDF81</td>
                                                            </tr>
                                                            <tr>
                                                                <td colspan="2" style="padding-top:12px;font-family:Arial,Helvetica,sans-serif;font-size:12px;line-height:1.5;color:#8a6d3f;">{{SECRET_NOTE}}</td>
                                                            </tr>
                                                        </table>
                                                    </td>
                                                </tr>
                                            </table>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="height:26px;font-size:0;line-height:0;">&nbsp;</td>
                                    </tr>
                                    {{DETAILS}}
                                    <tr>
                                        <td class="px" style="padding:26px 32px 0 32px;font-family:Arial,Helvetica,sans-serif;">
                                            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background-color:#fbf5e4;border-left:4px solid #e0c179;border-radius:4px 12px 12px 4px;">
                                                <tr>
                                                    <td style="padding:20px 22px;">
                                                        <p style="margin:0 0 10px 0;font-size:10px;font-weight:bold;letter-spacing:2.5px;text-transform:uppercase;color:#93722f;">{{TIPS_TITLE}}</p>
                                                        <p style="margin:0;font-size:15px;line-height:1.9;color:#4a4a3a;">
                                                            <span style="color:#c9a44f;">\u2726</span> {{TIP1}}<br>
                                                            <span style="color:#c9a44f;">\u2726</span> {{TIP2}}<br>
                                                            <span style="color:#c9a44f;">\u2726</span> {{TIP3}}
                                                        </p>
                                                    </td>
                                                </tr>
                                            </table>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td class="px" style="padding:30px 32px 34px 32px;font-family:Arial,Helvetica,sans-serif;">
                                            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
                                                <tr>
                                                    <td style="border-top:1px solid #e8e0d2;padding-top:20px;">
                                                        <p style="margin:0 0 12px 0;font-size:13px;line-height:1.65;color:#6b7f74;">{{FOOTER_NOTE}}</p>
                                                        <p style="margin:0;font-size:10px;letter-spacing:1.6px;text-transform:uppercase;color:#9aa89f;">Secret Santa Organizer</p>
                                                    </td>
                                                </tr>
                                            </table>
                                        </td>
                                    </tr>
                                </table>
                                <p style="margin:18px 0 0 0;font-family:Arial,Helvetica,sans-serif;font-size:11px;line-height:1.6;color:#7f9187;text-align:center;">{{CARD_FOOTER}}</p>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.replace("{{LANG}}", copy.language())
                .replace("{{TITLE}}", copy.assignmentHtmlTitle())
                .replace("{{PREHEADER}}", copy.assignmentPreheader())
                .replace("{{HEADING}}", copy.assignmentHeading())
                .replace("{{SUBTITLE}}", copy.assignmentSubtitle())
                .replace("{{INTRO}}", copy.assignmentIntro())
                .replace("{{ASSIGNED_LABEL}}", copy.assignmentAssignedLabel())
                .replace("{{SECRET_NOTE}}", copy.assignmentSecretNote())
                .replace("{{TIPS_TITLE}}", copy.assignmentTipsTitle())
                .replace("{{TIP1}}", copy.assignmentTip1())
                .replace("{{TIP2}}", copy.assignmentTip2())
                .replace("{{TIP3}}", copy.assignmentTip3())
                .replace("{{FOOTER_NOTE}}", copy.assignmentFooterNote())
                .replace("{{CARD_FOOTER}}", copy.assignmentCardFooter())
                .replace("{{GREETING}}", greeting)
                .replace("{{RECEIVER}}", safeReceiverName)
                .replace("{{DETAILS}}", details)
                .replace("{{YEAR}}", seasonYear);

        StringBuilder text = new StringBuilder();
        text.append(plainGreeting).append("\n\n");
        if (plainGameName.isEmpty()) {
            text.append(copy.assignmentTextNoGame());
        } else {
            text.append(copy.assignmentTextWithGame().formatted(plainGameName));
        }
        text.append(copy.assignmentTextAssignedLabel()).append("\n")
                .append(plainReceiverName).append("\n\n");
        text.append(copy.assignmentTextWishListLabel()).append("\n")
                .append(wishList).append("\n\n");
        if (price != null) {
            text.append(copy.assignmentTextPriceLabel()).append("\n")
                    .append(price).append("\n\n");
        }
        if (exchangeDate != null) {
            text.append(copy.assignmentTextDateLabel()).append("\n")
                    .append(exchangeDate).append("\n\n");
        }
        text.append(copy.assignmentTextTipsTitle()).append("\n")
                .append("\u2726 ").append(copy.assignmentTip1()).append("\n")
                .append("\u2726 ").append(copy.assignmentTip2()).append("\n")
                .append("\u2726 ").append(copy.assignmentTip3()).append("\n\n")
                .append(copy.assignmentTextFooter());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sender", Map.of(
                "email", fromAddress == null ? "" : fromAddress,
                "name", singleLine(senderName).isEmpty()
                        ? "Secret Santa Organizer" : singleLine(senderName)));
        payload.put("to", List.of(Map.of(
                "email", giver.getEmail() == null ? "" : giver.getEmail(),
                "name", singleLine(giver.getName()))));
        payload.put("subject", seasonYear.isEmpty()
                ? copy.assignmentSubjectNoYear()
                : copy.assignmentSubjectWithYear().formatted(game.getExchangeDate().getYear()));
        payload.put("htmlContent", htmlContent);
        payload.put("textContent", text.toString());

        // Jackson handles JSON escaping, preventing broken payloads or injection.
        return objectMapper.writeValueAsString(payload);
    }

    private static String detailRow(String label, String valueHtml) {
        return """
                <tr>
                    <td class="px" style="padding:0 32px;">
                        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
                            <tr>
                                <td style="padding:15px 0;border-bottom:1px solid #ece4d5;">
                                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
                                        <tr>
                                            <td width="18" valign="top" style="padding-top:7px;">
                                                <div style="width:7px;height:7px;background-color:#d5b26a;border-radius:50%;font-size:0;line-height:0;">&nbsp;</div>
                                            </td>
                                            <td style="padding-left:6px;font-family:Arial,Helvetica,sans-serif;">
                                                <p style="margin:0 0 4px 0;font-size:10px;font-weight:bold;letter-spacing:2px;text-transform:uppercase;color:#8b9b91;">{{LABEL}}</p>
                                                <p style="margin:0;font-size:16px;line-height:1.6;color:#1b2a22;">{{VALUE}}</p>
                                            </td>
                                        </tr>
                                    </table>
                                </td>
                            </tr>
                        </table>
                    </td>
                </tr>
                """.replace("{{LABEL}}", label).replace("{{VALUE}}", valueHtml);
    }

    private static String escapeMultiline(String value) {
        String normalized = value.replace("\r\n", "\n").replace('\r', '\n');
        return HtmlUtils.htmlEscape(normalized).replace("\n", "<br>");
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength) + "...";
    }

    private static String singleLine(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n]+", " ").trim();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isValidEmail(String email) {
        return email != null
                && !email.isBlank()
                && email.indexOf('@') > 0
                && !email.contains("\r")
                && !email.contains("\n");
    }
}
