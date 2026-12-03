package com.kdmm.secretsanta.security;

import com.kdmm.secretsanta.i18n.ApiMessages;
import com.kdmm.secretsanta.i18n.RequestLocale;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;

/**
 * Applies rate limits to the actions that can trigger emails, create data or
 * guess an organizer password. Behind Render the edge proxy appends the client
 * address, so the last X-Forwarded-For hop is the trusted one; earlier hops are
 * client-supplied and must not be used. Falls back to the remote address when
 * the header is missing or malformed.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final Duration CREATE_WINDOW = Duration.ofHours(1);
    private static final Duration JOIN_WINDOW = Duration.ofMinutes(1);
    private static final Duration ASSIGN_WINDOW = Duration.ofMinutes(1);
    private static final Duration CONFIRM_WINDOW = Duration.ofMinutes(1);
    private static final Duration DELETE_WINDOW = Duration.ofMinutes(1);
    private static final Duration PASSWORD_RESET_WINDOW = Duration.ofMinutes(15);

    private final RateLimiter rateLimiter;
    private final ApiMessages messages;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final boolean enabled;
    private final int createGamesPerHour;
    private final int joinPerMinute;
    private final int assignPerMinute;
    private final int confirmPerMinute;
    private final int deleteParticipantPerMinute;
    private final int deleteGamePerMinute;
    private final int passwordResetPer15Minutes;
    private final int passwordResetConfirmPerMinute;

    public RateLimitFilter(
            RateLimiter rateLimiter,
            ApiMessages messages,
            @Value("${app.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.create-games-per-hour:5}") int createGamesPerHour,
            @Value("${app.rate-limit.join-per-minute:10}") int joinPerMinute,
            @Value("${app.rate-limit.assign-per-minute:3}") int assignPerMinute,
            @Value("${app.rate-limit.confirm-per-minute:20}") int confirmPerMinute,
            @Value("${app.rate-limit.delete-participant-per-minute:10}") int deleteParticipantPerMinute,
            @Value("${app.rate-limit.delete-game-per-minute:5}") int deleteGamePerMinute,
            @Value("${app.rate-limit.password-reset-per-15-minutes:5}") int passwordResetPer15Minutes,
            @Value("${app.rate-limit.password-reset-confirm-per-minute:10}")
            int passwordResetConfirmPerMinute) {
        this.rateLimiter = rateLimiter;
        this.messages = messages;
        this.enabled = enabled;
        this.createGamesPerHour = createGamesPerHour;
        this.joinPerMinute = joinPerMinute;
        this.assignPerMinute = assignPerMinute;
        this.confirmPerMinute = confirmPerMinute;
        this.deleteParticipantPerMinute = deleteParticipantPerMinute;
        this.deleteGamePerMinute = deleteGamePerMinute;
        this.passwordResetPer15Minutes = passwordResetPer15Minutes;
        this.passwordResetConfirmPerMinute = passwordResetConfirmPerMinute;
        log.info("Rate limits: enabled={}, createGames={}/h, join={}/min, assign={}/min, "
                        + "confirm={}/min, deleteParticipant={}/min, deleteGame={}/min, "
                        + "passwordReset={}/15min, passwordResetConfirm={}/min",
                enabled, createGamesPerHour, joinPerMinute, assignPerMinute,
                confirmPerMinute, deleteParticipantPerMinute, deleteGamePerMinute,
                passwordResetPer15Minutes, passwordResetConfirmPerMinute);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        Limit limit = resolveLimit(request.getMethod(), path);
        if (limit == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = clientIp(request) + ":" + limit.name();
        if (!rateLimiter.tryAcquire(key, limit.maxRequests(), limit.window())) {
            log.warn("Rate limit exceeded: rule={}, method={}, path={}, ip={}, maxRequests={}, windowSeconds={}",
                    limit.name(), request.getMethod(), path, clientIp(request),
                    limit.maxRequests(), limit.window().toSeconds());
            // This filter runs before Spring MVC, so LocaleContextHolder is not
            // populated yet. Negotiate the header directly with the same
            // fallback rules the rest of the API uses.
            Locale locale = RequestLocale.from(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setHeader(HttpHeaders.RETRY_AFTER,
                    String.valueOf(limit.window().toSeconds()));
            response.setHeader(HttpHeaders.CONTENT_LANGUAGE, locale.toLanguageTag());
            objectMapper.writeValue(response.getWriter(),
                    Map.of("error", messages.get(locale, "error.rateLimit")));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private Limit resolveLimit(String method, String path) {
        if ("POST".equalsIgnoreCase(method)) {
            if (path.matches("/api/games/?")) {
                return new Limit("create-game", createGamesPerHour, CREATE_WINDOW);
            }
            if (path.matches("/api/games/[^/]+/participants/?")) {
                return new Limit("join-game", joinPerMinute, JOIN_WINDOW);
            }
            if (path.matches("/api/games/[^/]+/assign/?")) {
                return new Limit("assign-game", assignPerMinute, ASSIGN_WINDOW);
            }
            if (path.matches("/api/participants/confirm/?")) {
                return new Limit("confirm-participant", confirmPerMinute, CONFIRM_WINDOW);
            }
            if (path.matches("/api/games/[^/]+/password-reset/?")) {
                return new Limit("request-password-reset", passwordResetPer15Minutes,
                        PASSWORD_RESET_WINDOW);
            }
            if (path.matches("/api/password-reset/confirm/?")) {
                return new Limit("confirm-password-reset", passwordResetConfirmPerMinute,
                        CONFIRM_WINDOW);
            }
        }

        if ("DELETE".equalsIgnoreCase(method)) {
            // Check the longer path first: it must not be treated as a game delete.
            if (path.matches("/api/games/[^/]+/participants/[^/]+/?")) {
                return new Limit("delete-participant", deleteParticipantPerMinute, DELETE_WINDOW);
            }
            if (path.matches("/api/games/[^/]+/?")) {
                return new Limit("delete-game", deleteGamePerMinute, DELETE_WINDOW);
            }
        }

        return null;
    }

    String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            // The trusted edge proxy appends the address it observed, so the
            // last hop is the only one a client cannot forge. Earlier values
            // are accepted only to keep the header well-formed.
            String[] hops = forwarded.split(",");
            String candidate = hops[hops.length - 1].trim();
            if (isIpLiteral(candidate)) {
                return candidate;
            }
        }
        return request.getRemoteAddr();
    }

    /**
     * Cheap syntax check so a forged header cannot inject arbitrary text into
     * rate-limit keys or logs. Accepts IPv4 and bracketed/unbracketed IPv6.
     */
    private boolean isIpLiteral(String value) {
        if (value.isEmpty() || value.length() > 45) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean allowed = (c >= '0' && c <= '9')
                    || (c >= 'a' && c <= 'f')
                    || (c >= 'A' && c <= 'F')
                    || c == '.' || c == ':' || c == '[' || c == ']';
            if (!allowed) {
                return false;
            }
        }
        return true;
    }

    private record Limit(String name, int maxRequests, Duration window) {}
}
