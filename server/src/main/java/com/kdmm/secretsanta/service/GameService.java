package com.kdmm.secretsanta.service;

import com.kdmm.secretsanta.dto.AssignmentResult;
import com.kdmm.secretsanta.dto.ConfirmationResult;
import com.kdmm.secretsanta.dto.GameJoinStats;
import com.kdmm.secretsanta.dto.GameRequest;
import com.kdmm.secretsanta.dto.GameStatsDTO;
import com.kdmm.secretsanta.dto.JoinResult;
import com.kdmm.secretsanta.dto.ParticipantDTO;
import com.kdmm.secretsanta.dto.ParticipantListResponse;
import com.kdmm.secretsanta.dto.ParticipantRequest;
import com.kdmm.secretsanta.exception.AlreadyAssignedException;
import com.kdmm.secretsanta.exception.DuplicateEmailException;
import com.kdmm.secretsanta.exception.GameNotFoundException;
import com.kdmm.secretsanta.exception.InsufficientParticipantsException;
import com.kdmm.secretsanta.exception.InvalidConfirmationTokenException;
import com.kdmm.secretsanta.exception.InvalidGamePasswordException;
import com.kdmm.secretsanta.exception.InvalidPasswordResetTokenException;
import com.kdmm.secretsanta.exception.ParticipantLimitException;
import com.kdmm.secretsanta.exception.ParticipantNotFoundException;
import com.kdmm.secretsanta.model.Game;
import com.kdmm.secretsanta.model.Participant;
import com.kdmm.secretsanta.repository.GameRepository;
import com.kdmm.secretsanta.repository.ParticipantRepository;
import com.kdmm.secretsanta.util.EmailMasker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
public class GameService {

    private static final Logger log = LoggerFactory.getLogger(GameService.class);
    private static final int MAX_PARTICIPANTS = 100;
    private static final int MIN_PARTICIPANTS = 3;
    /** Upper bound for waiting on the mail provider before answering the request. */
    private static final int EMAIL_WAIT_SECONDS = 20;
    /** A confirmation link stays valid for two days. */
    private static final int CONFIRMATION_VALID_HOURS = 48;
    /** Do not resend a confirmation to the same address more often than this. */
    private static final int CONFIRMATION_RESEND_COOLDOWN_MINUTES = 2;
    private static final int CONFIRMATION_WAIT_SECONDS = 10;
    /** A password reset link is deliberately short-lived. */
    private static final int PASSWORD_RESET_VALID_MINUTES = 60;
    private static final int PASSWORD_RESET_COOLDOWN_MINUTES = 2;

    private final GameRepository gameRepo;
    private final ParticipantRepository participantRepo;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final String frontendUrl;
    private final SecureRandom random = new SecureRandom();

    public GameService(GameRepository gameRepo,
                       ParticipantRepository participantRepo,
                       EmailService emailService,
                       PasswordEncoder passwordEncoder,
                       @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.gameRepo = gameRepo;
        this.participantRepo = participantRepo;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.frontendUrl = frontendUrl == null
                ? "http://localhost:5173"
                : frontendUrl.trim().replaceAll("/+$", "");
    }

    @Transactional
    public String createGame(GameRequest request) {
        log.info("Creating new Secret Santa game: {}", request.name());

        String gameId = generateGameCode();
        Game game = new Game();
        game.setId(gameId);
        game.setName(request.name());
        game.setMaxPrice(request.maxPrice());
        game.setExchangeDate(request.exchangeDate());
        game.setAssignmentsDone(false);
        game.setAdminPasswordHash(passwordEncoder.encode(request.adminPassword()));
        game.setOwnerEmail(normalizeEmail(request.ownerEmail()));

        gameRepo.save(game);
        log.info("Game created: game={}, maxPrice={}, exchangeDate={}",
                gameId, request.maxPrice(), request.exchangeDate());
        log.debug("Game created with ID: {}", gameId);

        return gameId;
    }

    /**
     * Joins a game and starts the double opt-in: the participant is stored as
     * unconfirmed and only enters the draw after opening the emailed link.
     *
     * <p>Not transactional on purpose: the row is committed before waiting on
     * Brevo, so a slow mail provider does not hold a database connection from
     * the small pool.</p>
     */
    public JoinResult addParticipant(String gameId, ParticipantRequest request) {
        String gameCode = normalizeGameCode(gameId);
        String email = normalizeEmail(request.email());
        log.info("Adding participant {} to game {}", EmailMasker.mask(email), gameCode);

        // One query resolves the game, the participant total and a duplicate
        // email. Every extra round trip to Supabase adds latency on the free
        // tier, so the checks are combined.
        GameJoinStats stats = gameRepo.findJoinStats(gameCode, email)
                .orElseThrow(() -> new GameNotFoundException(gameCode));

        if (stats.assignmentsDone()) {
            throw new AlreadyAssignedException(gameCode);
        }

        if (stats.total() >= MAX_PARTICIPANTS) {
            throw new ParticipantLimitException(MAX_PARTICIPANTS);
        }

        // A confirmed address is a real duplicate. An unconfirmed one belongs
        // to someone who may have lost the first email, so it is a resend.
        if (stats.confirmedMatches() > 0) {
            throw new DuplicateEmailException(email, gameCode);
        }

        Participant participant = null;
        if (stats.emailMatches() > 0) {
            participant = participantRepo.findByGameIdAndEmail(gameCode, email).orElse(null);

            if (participant != null && participant.getConfirmationSentAt() != null
                    && participant.getConfirmationSentAt().isAfter(
                            LocalDateTime.now().minusMinutes(CONFIRMATION_RESEND_COOLDOWN_MINUTES))) {
                log.info("Confirmation email not resent yet: game={}, recipient={}",
                        gameCode, EmailMasker.mask(email));
                return new JoinResult(JoinResult.Outcome.ALREADY_PENDING);
            }
        }

        if (participant == null) {
            participant = new Participant();
            participant.setName(request.name().trim());
            participant.setEmail(email);
            participant.setWishList(normalizeWishList(request.wishList()));
            // A reference avoids loading the game a second time.
            participant.setGame(gameRepo.getReferenceById(gameCode));
            participant.setEmailSent(false);
            participant.setConfirmed(false);
        } else {
            // Let the user fix their name or wishlist while confirming.
            participant.setName(request.name().trim());
            participant.setWishList(normalizeWishList(request.wishList()));
        }

        // The browser toggle is sent as Accept-Language, so each participant's
        // emails follow the language they actually chose.
        participant.setPreferredLanguage(currentLanguage());
        return startConfirmation(participant, stats.name());
    }

    /**
     * Marks a participant as confirmed if the token is known and still valid.
     * Reopening a used link is idempotent, so a page reload does not show an
     * error after a successful confirmation.
     */
    @Transactional
    public ConfirmationResult confirmParticipant(String token) {
        String normalized = token == null ? null : token.trim();
        Participant participant = normalized == null || normalized.isEmpty()
                ? null
                : participantRepo.findByConfirmationToken(normalized).orElse(null);

        if (participant == null || participant.getGame() == null) {
            throw new InvalidConfirmationTokenException();
        }

        Game game = participant.getGame();

        if (participant.isConfirmed()) {
            return new ConfirmationResult(game.getId(), game.getName(), participant.getName());
        }

        if (participant.getConfirmationTokenExpiresAt() == null
                || participant.getConfirmationTokenExpiresAt().isBefore(LocalDateTime.now())) {
            throw new InvalidConfirmationTokenException();
        }

        // Once the draw is done, late arrivals would not receive an assignment.
        if (game.isAssignmentsDone()) {
            throw new AlreadyAssignedException(game.getId());
        }

        participant.setConfirmed(true);
        participant.setConfirmationSentAt(null);
        participantRepo.save(participant);

        log.info("Participant confirmed: game={}, participantId={}",
                game.getId(), participant.getId());
        return new ConfirmationResult(game.getId(), game.getName(), participant.getName());
    }

    @Transactional
    public AssignmentResult assignSecretSantas(String gameId, String adminPassword) {
        String gameCode = normalizeGameCode(gameId);
        long startedAt = System.nanoTime();
        log.info("Assigning Secret Santas for game: {}", gameCode);

        Game game = gameRepo.findById(gameCode)
                .orElseThrow(() -> new GameNotFoundException(gameCode));

        requireAdmin(game, adminPassword);

        if (game.isAssignmentsDone()) {
            log.warn("Draw rejected: game {} was already drawn", gameCode);
            throw new AlreadyAssignedException(gameCode);
        }

        List<Participant> allParticipants = participantRepo.findByGameId(gameCode);
        List<Participant> participants = allParticipants.stream()
                .filter(Participant::isConfirmed)
                .toList();

        if (participants.size() < allParticipants.size()) {
            log.info("Draw ignores {} unconfirmed participants: game={}",
                    allParticipants.size() - participants.size(), gameCode);
        }

        if (participants.size() < MIN_PARTICIPANTS) {
            log.warn("Draw rejected: game {} has {} confirmed participants, at least {} are required",
                    gameCode, participants.size(), MIN_PARTICIPANTS);
            throw new InsufficientParticipantsException(participants.size(), MIN_PARTICIPANTS);
        }

        log.info("Draw started: game={}, participants={}", gameCode, participants.size());

        List<Participant> receivers = createValidReceiverAssignment(participants);

        int emailsDispatched = executeSecretSantaAssignments(participants, receivers, game);

        game.setAssignmentsDone(true);
        gameRepo.save(game);

        log.info("Draw finished: game={}, participants={}, emailsAccepted={}, emailsFailed={}, durationMs={}",
                gameCode, participants.size(), emailsDispatched,
                participants.size() - emailsDispatched, elapsedMillis(startedAt));

        if (emailsDispatched < participants.size()) {
            log.warn("Some assignment emails could not be sent. Check MAIL_FROM and BREVO_API_KEY on the server.");
        }

        return new AssignmentResult(emailsDispatched, participants.size());
    }

    /**
     * Builds a receiver list that is a cyclic permutation of the givers.
     *
     * <p>Uses the Sattolo algorithm: a uniformly random cyclic permutation.
     * By construction every participant moves to a different position, so:
     * <ul>
     *   <li>nobody is assigned to themselves (no self-gifting), and</li>
     *   <li>each participant appears exactly once as a receiver (no duplicates).</li>
     * </ul>
     * Unlike the previous retry-based shuffle, it always succeeds on the first
     * attempt (for 2+ participants) and does not bias the result.</p>
     */
    private List<Participant> createValidReceiverAssignment(List<Participant> participants) {
        List<Participant> receivers = new ArrayList<>(participants);

        // Sattolo's algorithm: j is drawn from [0, i) so index i never keeps its value.
        for (int i = receivers.size() - 1; i > 0; i--) {
            int j = random.nextInt(i);
            Collections.swap(receivers, i, j);
        }

        return receivers;
    }


    // Executes the actual Secret Santa assignments and sends emails
    private int executeSecretSantaAssignments(List<Participant> givers,
                                              List<Participant> receivers,
                                              Game game) {
        List<CompletableFuture<Boolean>> pending = new ArrayList<>(givers.size());

        for (int i = 0; i < givers.size(); i++) {
            Participant giver = givers.get(i);
            Participant receiver = receivers.get(i);

            giver.setAssignedToEmail(receiver.getEmail());
            participantRepo.save(giver);

            if (log.isDebugEnabled()) {
                log.debug("Assignment pair: game={}, giver={}, receiver={}",
                        game.getId(), EmailMasker.mask(giver.getEmail()),
                        EmailMasker.mask(receiver.getEmail()));
            }

            pending.add(emailService.sendAssignment(giver, receiver, game));
        }

        return waitForDeliveries(pending);
    }

    /**
     * Emails are sent in parallel, so the draw does not wait for each HTTP call
     * in sequence. The wait is bounded: anything still pending after the
     * deadline is reported as not sent instead of blocking the request.
     */
    private int waitForDeliveries(List<CompletableFuture<Boolean>> pending) {
        if (pending.isEmpty()) {
            return 0;
        }

        try {
            CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new))
                    .get(EMAIL_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            log.error("Timed out after {} s waiting for the mail provider.", EMAIL_WAIT_SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Interrupted while waiting for the mail provider.");
        } catch (ExecutionException e) {
            log.error("Unexpected error while waiting for the mail provider: {}", e.getMessage());
        }

        int sent = 0;
        for (CompletableFuture<Boolean> delivery : pending) {
            if (delivery.isDone()
                    && !delivery.isCompletedExceptionally()
                    && !delivery.isCancelled()
                    && Boolean.TRUE.equals(delivery.getNow(false))) {
                sent++;
            }
        }

        long pendingCount = pending.stream().filter(delivery -> !delivery.isDone()).count();
        if (pendingCount > 0) {
            log.error("{} assignment emails were still pending when the draw finished", pendingCount);
        }

        return sent;
    }

    private static long elapsedMillis(long startedAtNanos) {
        return (System.nanoTime() - startedAtNanos) / 1_000_000;
    }

    @Transactional(readOnly = true)
    public GameStatsDTO getStats() {
        // Two count queries are enough here: this endpoint is informational and
        // returns no game identifiers.
        return new GameStatsDTO(gameRepo.count(), participantRepo.count());
    }

    @Transactional
    public void deleteParticipant(String gameId, Long participantId, String adminPassword) {
        String gameCode = normalizeGameCode(gameId);
        log.info("Deleting participant {} from game {}", participantId, gameCode);

        Game game = gameRepo.findById(gameCode)
                .orElseThrow(() -> new GameNotFoundException(gameCode));

        requireAdmin(game, adminPassword);

        // Once the draw is done, the assignment pairs must stay intact.
        if (game.isAssignmentsDone()) {
            throw new AlreadyAssignedException(gameCode);
        }

        Participant participant = participantRepo.findById(participantId)
                .orElseThrow(() -> new ParticipantNotFoundException(participantId));

        // Prevent deleting a participant that belongs to a different game.
        if (participant.getGame() == null || !gameCode.equals(participant.getGame().getId())) {
            throw new ParticipantNotFoundException(participantId);
        }

        participantRepo.delete(participant);
        log.debug("Participant {} deleted from game {}", participantId, gameCode);
    }

    /**
     * Deletes a game and, through the cascade, all of its participants. Allowed
     * after the draw too: the assignments already live in the participants'
     * inboxes, so the organizer can clean up.
     */
    @Transactional
    public void deleteGame(String gameId, String adminPassword) {
        String gameCode = normalizeGameCode(gameId);
        log.info("Deleting game {}", gameCode);

        Game game = gameRepo.findById(gameCode)
                .orElseThrow(() -> new GameNotFoundException(gameCode));

        requireAdmin(game, adminPassword);

        gameRepo.delete(game);
        log.info("Game deleted: {}", gameCode);
    }

    @Transactional(readOnly = true)
    public ParticipantListResponse getParticipants(String gameCode) {
        String normalizedCode = normalizeGameCode(gameCode);

        Game game = gameRepo.findById(normalizedCode)
                .orElseThrow(() -> new GameNotFoundException(gameCode));

        List<ParticipantDTO> participants = participantRepo.findByGameId(normalizedCode).stream()
                .map(p -> new ParticipantDTO(
                        p.getId(),
                        p.getName(),
                        p.getEmail(),
                        p.getAssignedToEmail() != null,
                        p.isConfirmed()
                ))
                .toList();

        boolean passwordRequired = game.getAdminPasswordHash() != null;
        boolean recoveryAvailable = passwordRequired && game.getOwnerEmail() != null;
        return new ParticipantListResponse(participants, passwordRequired, recoveryAvailable);
    }

    /**
     * Starts the owner-only password recovery. The response is intentionally
     * identical for every input, so the endpoint cannot be used to discover
     * games or owner addresses.
     */
    @Transactional
    public void requestPasswordReset(String gameId, String email) {
        String gameCode = normalizeGameCode(gameId);
        Game game = gameRepo.findById(gameCode).orElse(null);
        if (game == null || !canRecoverPassword(game, email)) {
            log.info("Password reset requested for game={} without a matching owner", gameCode);
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        if (game.getPasswordResetSentAt() != null
                && game.getPasswordResetSentAt().isAfter(
                        now.minusMinutes(PASSWORD_RESET_COOLDOWN_MINUTES))) {
            log.info("Password reset email not resent yet: game={}", gameCode);
            return;
        }

        String token = generateConfirmationToken();
        game.setPasswordResetTokenHash(hashToken(token));
        game.setPasswordResetExpiresAt(now.plusMinutes(PASSWORD_RESET_VALID_MINUTES));
        game.setPasswordResetSentAt(now);
        gameRepo.save(game);

        // Do not wait on Brevo: the response is the same whether the address
        // matches or not, and the request should stay fast.
        emailService.sendPasswordReset(
                game.getName(), game.getOwnerEmail(), resetUrl(token), currentLanguage());
        log.info("Password reset email queued: game={}, recipient={}",
                gameCode, EmailMasker.mask(game.getOwnerEmail()));
    }

    @Transactional
    public void confirmPasswordReset(String token, String newPassword) {
        String normalized = token == null ? null : token.trim();
        if (normalized == null || normalized.isEmpty()) {
            throw new InvalidPasswordResetTokenException();
        }

        Game game = gameRepo.findByPasswordResetTokenHash(hashToken(normalized))
                .orElseThrow(InvalidPasswordResetTokenException::new);

        if (game.getPasswordResetExpiresAt() == null
                || game.getPasswordResetExpiresAt().isBefore(LocalDateTime.now())) {
            throw new InvalidPasswordResetTokenException();
        }

        game.setAdminPasswordHash(passwordEncoder.encode(newPassword));
        game.setPasswordResetTokenHash(null);
        game.setPasswordResetExpiresAt(null);
        game.setPasswordResetSentAt(null);
        gameRepo.save(game);

        log.info("Organizer password reset: game={}", game.getId());
    }

    /**
     * Wrong or missing password for a protected game. Legacy games have no
     * hash and keep the previous behaviour (the game code is the only access).
     */
    private void requireAdmin(Game game, String adminPassword) {
        String hash = game.getAdminPasswordHash();
        if (hash == null) {
            return;
        }

        if (adminPassword == null || adminPassword.isBlank()
                || !passwordEncoder.matches(adminPassword, hash)) {
            log.warn("Admin action rejected: wrong organizer password for game {}", game.getId());
            throw new InvalidGamePasswordException();
        }

        // Opportunistically migrate legacy hashes and old pepper versions
        // after a successful check, so rotation does not require a mass update.
        if (passwordEncoder.upgradeEncoding(hash)) {
            game.setAdminPasswordHash(passwordEncoder.encode(adminPassword));
            gameRepo.save(game);
            log.info("Organizer password hash upgraded for game {}", game.getId());
        }
    }

    private JoinResult startConfirmation(Participant participant, String gameName) {
        String token = generateConfirmationToken();
        participant.setConfirmationToken(token);
        participant.setConfirmationTokenExpiresAt(
                LocalDateTime.now().plusHours(CONFIRMATION_VALID_HOURS));
        participant.setConfirmationSentAt(null);

        boolean isNew = participant.getId() == null;
        try {
            participantRepo.save(participant);
        } catch (DataIntegrityViolationException e) {
            if (!isNew) {
                throw e;
            }
            // Two simultaneous joins can both pass the duplicate check. The
            // unique index keeps one row; answer the loser like a pending
            // confirmation instead of returning a 500.
            log.info("Concurrent join ignored for game={}, recipient={}",
                    participant.getGame() == null ? "unknown" : participant.getGame().getId(),
                    EmailMasker.mask(participant.getEmail()));
            return new JoinResult(JoinResult.Outcome.ALREADY_PENDING);
        }

        boolean sent = sendConfirmation(participant, gameName, confirmationUrl(token));
        if (sent) {
            participant.setConfirmationSentAt(LocalDateTime.now());
            participantRepo.save(participant);
            log.info("Confirmation email sent: game={}, recipient={}",
                    participant.getGame() == null ? "unknown" : participant.getGame().getId(),
                    EmailMasker.mask(participant.getEmail()));
            return new JoinResult(JoinResult.Outcome.CONFIRMATION_SENT);
        }

        log.warn("Confirmation email could not be sent: recipient={}",
                EmailMasker.mask(participant.getEmail()));
        return new JoinResult(JoinResult.Outcome.EMAIL_FAILED);
    }

    private boolean sendConfirmation(Participant participant, String gameName, String url) {
        try {
            CompletableFuture<Boolean> delivery = emailService.sendJoinConfirmation(
                    participant.getName(), participant.getEmail(), gameName, url,
                    participant.getPreferredLanguage());
            return delivery != null
                    && Boolean.TRUE.equals(delivery.get(CONFIRMATION_WAIT_SECONDS, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Interrupted while sending the confirmation email to {}",
                    EmailMasker.mask(participant.getEmail()));
            return false;
        } catch (TimeoutException e) {
            log.error("Timed out after {} s sending the confirmation email to {}",
                    CONFIRMATION_WAIT_SECONDS, EmailMasker.mask(participant.getEmail()));
            return false;
        } catch (ExecutionException e) {
            log.error("Confirmation email failed for {}: {}",
                    EmailMasker.mask(participant.getEmail()), e.getMessage());
            return false;
        }
    }

    private String confirmationUrl(String token) {
        return frontendUrl + "/confirmar?token=" + token;
    }

    private String resetUrl(String token) {
        // The fragment never reaches server logs or referrers.
        return frontendUrl + "/recuperar#token=" + token;
    }

    /**
     * Only the owner address stored at creation can start a reset. Legacy
     * games have no owner email, so they deliberately cannot recover.
     */
    private static boolean canRecoverPassword(Game game, String email) {
        String normalized = normalizeEmail(email);
        return game.getAdminPasswordHash() != null
                && game.getOwnerEmail() != null
                && normalized != null
                && normalized.equals(normalizeEmail(game.getOwnerEmail()));
    }

    private static String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private String generateConfirmationToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String normalizeGameCode(String gameCode) {
        return gameCode == null ? null : gameCode.trim().toUpperCase(Locale.ROOT);
    }

    private static String currentLanguage() {
        return "en".equals(LocaleContextHolder.getLocale().getLanguage()) ? "en" : "es";
    }

    private static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeWishList(String wishList) {
        if (wishList == null) {
            return null;
        }
        String trimmed = wishList.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String generateGameCode() {
        String code = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        log.trace("Generated game code: {}", code);
        return code;
    }
}
