package com.kdmm.secretsanta.controller;

import com.kdmm.secretsanta.exception.AlreadyAssignedException;
import com.kdmm.secretsanta.exception.DuplicateEmailException;
import com.kdmm.secretsanta.exception.GameNotFoundException;
import com.kdmm.secretsanta.exception.InsufficientParticipantsException;
import com.kdmm.secretsanta.exception.InvalidConfirmationTokenException;
import com.kdmm.secretsanta.exception.InvalidGamePasswordException;
import com.kdmm.secretsanta.exception.InvalidPasswordResetTokenException;
import com.kdmm.secretsanta.exception.LocalizedException;
import com.kdmm.secretsanta.exception.ParticipantLimitException;
import com.kdmm.secretsanta.exception.ParticipantNotFoundException;
import com.kdmm.secretsanta.i18n.ApiMessages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ApiMessages messages;

    public GlobalExceptionHandler(ApiMessages messages) {
        this.messages = messages;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationExceptions(
            MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error ->
                errors.put(error.getField(), error.getDefaultMessage()));
        log.info("Request validation failed on fields: {}", errors.keySet());
        return respond(HttpStatus.BAD_REQUEST, errors);
    }

    @ExceptionHandler({GameNotFoundException.class, ParticipantNotFoundException.class})
    public ResponseEntity<Map<String, String>> handleNotFoundException(RuntimeException ex) {
        log.info("Request rejected, resource not found: {}", ex.getMessage());
        return respond(HttpStatus.NOT_FOUND, localizedError(ex));
    }

    @ExceptionHandler({AlreadyAssignedException.class, DuplicateEmailException.class,
            ParticipantLimitException.class})
    public ResponseEntity<Map<String, String>> handleConflictException(RuntimeException ex) {
        log.info("Request rejected, conflict: {}", ex.getMessage());
        return respond(HttpStatus.CONFLICT, localizedError(ex));
    }

    @ExceptionHandler(InsufficientParticipantsException.class)
    public ResponseEntity<Map<String, String>> handleInsufficientParticipants(
            InsufficientParticipantsException ex) {
        log.info("Request rejected, not enough participants: {}", ex.getMessage());
        return respond(HttpStatus.BAD_REQUEST, localizedError(ex));
    }

    /**
     * The game exists but the organizer password is missing or wrong. 403 is
     * used instead of 401 because there is no authentication scheme or login.
     */
    @ExceptionHandler(InvalidGamePasswordException.class)
    public ResponseEntity<Map<String, String>> handleInvalidGamePassword(
            InvalidGamePasswordException ex) {
        log.info("Request rejected, invalid game password");
        return respond(HttpStatus.FORBIDDEN, localizedError(ex));
    }

    @ExceptionHandler(InvalidConfirmationTokenException.class)
    public ResponseEntity<Map<String, String>> handleInvalidConfirmationToken(
            InvalidConfirmationTokenException ex) {
        log.info("Request rejected, invalid confirmation token");
        return respond(HttpStatus.BAD_REQUEST, localizedError(ex));
    }

    @ExceptionHandler(InvalidPasswordResetTokenException.class)
    public ResponseEntity<Map<String, String>> handleInvalidPasswordResetToken(
            InvalidPasswordResetTokenException ex) {
        log.info("Request rejected, invalid password reset token");
        return respond(HttpStatus.BAD_REQUEST, localizedError(ex));
    }

    /**
     * Unknown paths are a normal client mistake, not a server failure. They are
     * answered with a plain 404 instead of being logged as an unhandled error.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> handleNoResource(NoResourceFoundException ex) {
        log.debug("Unknown path requested: {}", ex.getResourcePath());
        return respond(HttpStatus.NOT_FOUND,
                Map.of("error", messages.get("error.resource.notFound")));
    }

    /**
     * Last resort. Internal details are logged, never returned to the client.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleUnexpectedException(Exception ex) {
        log.error("Unhandled exception", ex);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR,
                Map.of("error", messages.get("error.unexpected")));
    }

    private Map<String, String> localizedError(RuntimeException ex) {
        LocalizedException localized = (LocalizedException) ex;
        return Map.of("error", messages.get(
                localized.getMessageKey(), localized.getMessageArgs()));
    }

    /**
     * Echo the locale that produced the body so clients and caches can tell
     * Spanish and English responses apart.
     */
    private ResponseEntity<Map<String, String>> respond(
            HttpStatus status, Map<String, String> body) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.CONTENT_LANGUAGE,
                        LocaleContextHolder.getLocale().toLanguageTag())
                .body(body);
    }
}
