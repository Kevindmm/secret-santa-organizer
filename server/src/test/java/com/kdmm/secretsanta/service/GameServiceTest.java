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
import com.kdmm.secretsanta.security.PepperedPasswordEncoder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GameServiceTest {

    private static final String GAME_ID = "ABC12345";
    private static final String ADMIN_PASSWORD = "santa-2026";
    private static final String TEST_PEPPER =
            "test-only-pepper-0123456789abcdef0123456789abcdef";
    private static final String FRONTEND_URL = "https://app.test";
    private static final LocalDate EXCHANGE_DATE = LocalDate.of(2026, 12, 24);

    private GameRepository gameRepo;
    private ParticipantRepository participantRepo;
    private EmailService emailService;
    private PasswordEncoder passwordEncoder;
    private GameService gameService;

    @BeforeEach
    void setUp() {
        gameRepo = mock(GameRepository.class);
        participantRepo = mock(ParticipantRepository.class);
        emailService = mock(EmailService.class);
        // A low cost keeps the password tests fast; production uses cost 12.
        passwordEncoder = PepperedPasswordEncoder.fromConfig(TEST_PEPPER, "v1", "", 4);
        gameService = new GameService(
                gameRepo, participantRepo, emailService, passwordEncoder, FRONTEND_URL);
    }

    // ---------------------------------------------------------------
    // Draw: fair, no self-assignment and no duplicates
    // ---------------------------------------------------------------

    @RepeatedTest(25)
    @DisplayName("El sorteo no se autoasigna y cada participante recibe exactamente un regalo")
    void assignSecretSantas_createsFairDerangementWithoutDuplicates() {
        Game game = game(GAME_ID, false);
        List<Participant> participants = List.of(
                participant(1L, "ana@test.com"),
                participant(2L, "bruno@test.com"),
                participant(3L, "carla@test.com"),
                participant(4L, "diego@test.com"),
                participant(5L, "elena@test.com")
        );

        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(participants);
        when(emailService.sendAssignment(any(Participant.class), any(Participant.class), eq(game)))
                .thenReturn(CompletableFuture.completedFuture(true));

        gameService.assignSecretSantas(GAME_ID, null);

        Set<String> receivers = new HashSet<>();
        for (Participant giver : participants) {
            String receiverEmail = giver.getAssignedToEmail();
            assertNotNull(receiverEmail, "Todo participante debe tener una asignación");
            assertNotEquals(giver.getEmail(), receiverEmail, "Nadie puede regalarse a sí mismo");
            assertTrue(receivers.add(receiverEmail), "Ningún receptor puede repetirse");
        }

        Set<String> expected = participants.stream()
                .map(Participant::getEmail)
                .collect(Collectors.toSet());
        assertEquals(expected, receivers, "Todos deben ser elegidos exactamente una vez");

        assertTrue(game.isAssignmentsDone());
        verify(gameRepo).save(game);
        verify(emailService, times(participants.size()))
                .sendAssignment(any(Participant.class), any(Participant.class), eq(game));
    }

    @RepeatedTest(10)
    @DisplayName("El sorteo funciona con el mínimo de 3 participantes")
    void assignSecretSantas_worksWithThreeParticipants() {
        Game game = game(GAME_ID, false);
        List<Participant> participants = List.of(
                participant(1L, "ana@test.com"),
                participant(2L, "bruno@test.com"),
                participant(3L, "carla@test.com")
        );

        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(participants);
        when(emailService.sendAssignment(any(Participant.class), any(Participant.class), eq(game)))
                .thenReturn(CompletableFuture.completedFuture(true));

        gameService.assignSecretSantas(GAME_ID, null);

        Set<String> receivers = participants.stream()
                .map(Participant::getAssignedToEmail)
                .collect(Collectors.toSet());

        assertEquals(3, receivers.size());
        for (Participant giver : participants) {
            assertNotEquals(giver.getEmail(), giver.getAssignedToEmail());
        }
    }

    @Test
    @DisplayName("El resultado del sorteo informa de los emails entregados a Brevo")
    void assignSecretSantas_reportsDispatchedEmails() {
        Game game = game(GAME_ID, false);
        List<Participant> participants = List.of(
                participant(1L, "ana@test.com"),
                participant(2L, "bruno@test.com"),
                participant(3L, "carla@test.com")
        );

        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(participants);
        when(emailService.sendAssignment(any(Participant.class), any(Participant.class), eq(game)))
                .thenReturn(CompletableFuture.completedFuture(true));

        AssignmentResult result = gameService.assignSecretSantas(GAME_ID, null);

        assertEquals(3, result.emailsDispatched());
        assertEquals(3, result.participants());
    }

    @Test
    @DisplayName("Si no se puede enviar ningún email, el resultado no lo oculta")
    void assignSecretSantas_reportsWhenNoEmailWasDispatched() {
        Game game = game(GAME_ID, false);
        List<Participant> participants = List.of(
                participant(1L, "ana@test.com"),
                participant(2L, "bruno@test.com"),
                participant(3L, "carla@test.com")
        );

        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(participants);
        when(emailService.sendAssignment(any(Participant.class), any(Participant.class), eq(game)))
                .thenReturn(CompletableFuture.completedFuture(false));

        AssignmentResult result = gameService.assignSecretSantas(GAME_ID, null);

        assertEquals(0, result.emailsDispatched());
        assertEquals(3, result.participants());
        assertTrue(game.isAssignmentsDone(), "El sorteo se guarda aunque falle el correo");
    }

    @Test
    @DisplayName("No se puede sortear dos veces el mismo juego")
    void assignSecretSantas_throwsWhenAlreadyAssigned() {
        Game game = game(GAME_ID, true);
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));

        assertThrows(AlreadyAssignedException.class,
                () -> gameService.assignSecretSantas(GAME_ID, null));

        verify(participantRepo, never()).findByGameId(any());
        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("No se puede sortear con menos de 3 participantes")
    void assignSecretSantas_throwsWhenNotEnoughParticipants() {
        Game game = game(GAME_ID, false);
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(List.of(
                participant(1L, "ana@test.com"),
                participant(2L, "bruno@test.com")
        ));

        assertThrows(InsufficientParticipantsException.class,
                () -> gameService.assignSecretSantas(GAME_ID, null));

        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("El sorteo ignora a quien no ha confirmado el email")
    void assignSecretSantas_usesOnlyConfirmedParticipants() {
        Game game = game(GAME_ID, false);
        Participant unconfirmed = unconfirmedParticipant(4L, "diego@test.com");
        List<Participant> participants = List.of(
                participant(1L, "ana@test.com"),
                participant(2L, "bruno@test.com"),
                participant(3L, "carla@test.com"),
                unconfirmed
        );

        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(participants);
        when(emailService.sendAssignment(any(Participant.class), any(Participant.class), eq(game)))
                .thenReturn(CompletableFuture.completedFuture(true));

        AssignmentResult result = gameService.assignSecretSantas(GAME_ID, null);

        assertEquals(3, result.participants());
        assertEquals(3, result.emailsDispatched());
        assertNull(unconfirmed.getAssignedToEmail());
        verify(emailService, times(3))
                .sendAssignment(any(Participant.class), any(Participant.class), eq(game));
    }

    @Test
    @DisplayName("Los participantes sin confirmar no cuentan para el mínimo de 3")
    void assignSecretSantas_requiresThreeConfirmedParticipants() {
        Game game = game(GAME_ID, false);
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(List.of(
                participant(1L, "ana@test.com"),
                participant(2L, "bruno@test.com"),
                unconfirmedParticipant(3L, "carla@test.com")
        ));

        assertThrows(InsufficientParticipantsException.class,
                () -> gameService.assignSecretSantas(GAME_ID, null));

        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("Sortear un juego inexistente lanza GameNotFoundException")
    void assignSecretSantas_throwsWhenGameDoesNotExist() {
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.empty());

        assertThrows(GameNotFoundException.class,
                () -> gameService.assignSecretSantas(GAME_ID, null));
    }

    @Test
    @DisplayName("Sortear exige la contraseña correcta del organizador")
    void assignSecretSantas_requiresOrganizerPassword() {
        Game game = protectedGame(GAME_ID, false);
        List<Participant> participants = List.of(
                participant(1L, "ana@test.com"),
                participant(2L, "bruno@test.com"),
                participant(3L, "carla@test.com")
        );

        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(participants);
        when(emailService.sendAssignment(any(Participant.class), any(Participant.class), eq(game)))
                .thenReturn(CompletableFuture.completedFuture(true));

        assertThrows(InvalidGamePasswordException.class,
                () -> gameService.assignSecretSantas(GAME_ID, null));
        assertThrows(InvalidGamePasswordException.class,
                () -> gameService.assignSecretSantas(GAME_ID, "incorrecta"));
        verifyNoInteractions(emailService);
        assertFalse(game.isAssignmentsDone());

        AssignmentResult result = gameService.assignSecretSantas(GAME_ID, ADMIN_PASSWORD);

        assertEquals(3, result.participants());
        assertTrue(game.isAssignmentsDone());
    }

    @Test
    @DisplayName("Un juego antiguo sin contraseña sigue funcionando")
    void assignSecretSantas_allowsLegacyGameWithoutPassword() {
        Game game = game(GAME_ID, false);
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(List.of(
                participant(1L, "ana@test.com"),
                participant(2L, "bruno@test.com"),
                participant(3L, "carla@test.com")
        ));
        when(emailService.sendAssignment(any(Participant.class), any(Participant.class), eq(game)))
                .thenReturn(CompletableFuture.completedFuture(true));

        AssignmentResult result = gameService.assignSecretSantas(GAME_ID, null);

        assertEquals(3, result.participants());
    }

    // ---------------------------------------------------------------
    // Create game
    // ---------------------------------------------------------------

    @Test
    @DisplayName("Se puede crear un juego con presupuesto 0 € y la contraseña se guarda hasheada")
    void createGame_persistsRequestDataAndHashesPassword() {
        GameRequest request = new GameRequest(
                "Navidad en casa", BigDecimal.ZERO, EXCHANGE_DATE, ADMIN_PASSWORD,
                "OWNER@Example.com");

        String gameId = gameService.createGame(request);

        ArgumentCaptor<Game> captor = ArgumentCaptor.forClass(Game.class);
        verify(gameRepo).save(captor.capture());

        Game saved = captor.getValue();
        assertNotNull(gameId);
        assertEquals(8, gameId.length());
        assertEquals(gameId, saved.getId());
        assertEquals("Navidad en casa", saved.getName());
        assertEquals(0, saved.getMaxPrice().compareTo(BigDecimal.ZERO));
        assertEquals(EXCHANGE_DATE, saved.getExchangeDate());
        assertFalse(saved.isAssignmentsDone());
        assertNotNull(saved.getAdminPasswordHash());
        assertNotEquals(ADMIN_PASSWORD, saved.getAdminPasswordHash());
        assertTrue(passwordEncoder.matches(ADMIN_PASSWORD, saved.getAdminPasswordHash()));
        assertEquals("owner@example.com", saved.getOwnerEmail());
    }

    // ---------------------------------------------------------------
    // Password recovery
    // ---------------------------------------------------------------

    @Test
    @DisplayName("La recuperación solo envía el enlace al email del propietario")
    void requestPasswordReset_emailsOnlyTheOwner() {
        Game game = protectedGame(GAME_ID, false);
        game.setOwnerEmail("owner@example.com");
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));

        gameService.requestPasswordReset("abc12345", "OWNER@example.com");

        ArgumentCaptor<Game> captor = ArgumentCaptor.forClass(Game.class);
        verify(gameRepo).save(captor.capture());
        Game saved = captor.getValue();
        assertNotNull(saved.getPasswordResetTokenHash());
        assertEquals(64, saved.getPasswordResetTokenHash().length());
        assertNotNull(saved.getPasswordResetExpiresAt());
        assertTrue(saved.getPasswordResetExpiresAt().isAfter(LocalDateTime.now().plusMinutes(55)));
        assertNotNull(saved.getPasswordResetSentAt());
        verify(emailService).sendPasswordReset(
                eq("Navidad en casa"),
                eq("owner@example.com"),
                org.mockito.ArgumentMatchers.startsWith(FRONTEND_URL + "/recuperar#token="),
                anyString());
    }

    @Test
    @DisplayName("La recuperación no revela si el email no es el del propietario")
    void requestPasswordReset_ignoresOtherAddresses() {
        Game game = protectedGame(GAME_ID, false);
        game.setOwnerEmail("owner@example.com");
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));

        gameService.requestPasswordReset(GAME_ID, "other@example.com");

        verify(gameRepo, never()).save(any(Game.class));
        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("La recuperación respeta el enfriamiento de dos minutos")
    void requestPasswordReset_respectsCooldown() {
        Game game = protectedGame(GAME_ID, false);
        game.setOwnerEmail("owner@example.com");
        game.setPasswordResetSentAt(LocalDateTime.now().minusSeconds(30));
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));

        gameService.requestPasswordReset(GAME_ID, "owner@example.com");

        verify(gameRepo, never()).save(any(Game.class));
        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("Cambiar la contraseña rehashea y consume el token")
    void confirmPasswordReset_rehashesAndClearsToken() {
        Game game = protectedGame(GAME_ID, false);
        game.setPasswordResetExpiresAt(LocalDateTime.now().plusMinutes(30));
        when(gameRepo.findByPasswordResetTokenHash(anyString())).thenReturn(Optional.of(game));

        gameService.confirmPasswordReset("reset-token", "nueva-clave");

        verify(gameRepo).save(game);
        assertTrue(passwordEncoder.matches("nueva-clave", game.getAdminPasswordHash()));
        assertNull(game.getPasswordResetTokenHash());
        assertNull(game.getPasswordResetExpiresAt());
        assertNull(game.getPasswordResetSentAt());
    }

    @Test
    @DisplayName("Un token vacío, desconocido o caducado no cambia la contraseña")
    void confirmPasswordReset_rejectsInvalidTokens() {
        assertThrows(InvalidPasswordResetTokenException.class,
                () -> gameService.confirmPasswordReset(" ", "nueva-clave"));

        when(gameRepo.findByPasswordResetTokenHash(anyString())).thenReturn(Optional.empty());
        assertThrows(InvalidPasswordResetTokenException.class,
                () -> gameService.confirmPasswordReset("unknown", "nueva-clave"));

        Game expired = protectedGame(GAME_ID, false);
        expired.setPasswordResetExpiresAt(LocalDateTime.now().minusMinutes(1));
        when(gameRepo.findByPasswordResetTokenHash(anyString())).thenReturn(Optional.of(expired));
        assertThrows(InvalidPasswordResetTokenException.class,
                () -> gameService.confirmPasswordReset("expired", "nueva-clave"));
        verify(gameRepo, never()).save(any(Game.class));
    }

    // ---------------------------------------------------------------
    // Global stats
    // ---------------------------------------------------------------

    @Test
    @DisplayName("getStats devuelve solo los totales globales")
    void getStats_returnsOnlyGlobalCounts() {
        when(gameRepo.count()).thenReturn(7L);
        when(participantRepo.count()).thenReturn(23L);

        GameStatsDTO stats = gameService.getStats();

        assertEquals(7, stats.games());
        assertEquals(23, stats.participants());
    }

    @Test
    @DisplayName("getParticipants nunca devuelve el email completo")
    void getParticipants_masksEmailAddresses() {
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game(GAME_ID, false)));
        when(participantRepo.findByGameId(GAME_ID))
                .thenReturn(List.of(participant(1L, "ana@test.com")));

        ParticipantListResponse response = gameService.getParticipants("abc12345");
        List<ParticipantDTO> participants = response.participants();

        assertEquals(1, participants.size());
        assertEquals("an***@test.com", participants.get(0).email());
        assertNotEquals("ana@test.com", participants.get(0).email());
        assertFalse(response.passwordRequired());
        assertFalse(response.recoveryAvailable());
    }

    @Test
    @DisplayName("getParticipants informa de quién ha confirmado el email")
    void getParticipants_reportsConfirmationState() {
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game(GAME_ID, false)));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(List.of(
                participant(1L, "ana@test.com"),
                unconfirmedParticipant(2L, "bruno@test.com")
        ));

        ParticipantListResponse response = gameService.getParticipants(GAME_ID);
        List<ParticipantDTO> participants = response.participants();

        assertTrue(participants.get(0).confirmed());
        assertFalse(participants.get(1).confirmed());
    }

    @Test
    @DisplayName("getParticipants indica si el sorteo pide contraseña y si hay recuperación")
    void getParticipants_reportsPasswordAndRecoveryAvailability() {
        Game game = protectedGame(GAME_ID, false);
        game.setOwnerEmail("owner@example.com");
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findByGameId(GAME_ID)).thenReturn(List.of());

        ParticipantListResponse response = gameService.getParticipants(GAME_ID);

        assertTrue(response.passwordRequired());
        assertTrue(response.recoveryAvailable());
        assertTrue(response.participants().isEmpty());
    }

    // ---------------------------------------------------------------
    // Remove participant
    // ---------------------------------------------------------------

    @Test
    @DisplayName("Elimina un participante cuando el sorteo aún no se ha hecho")
    void deleteParticipant_removesParticipant() {
        Game game = game(GAME_ID, false);
        Participant participant = participant(7L, "ana@test.com");
        participant.setGame(game);

        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findById(7L)).thenReturn(Optional.of(participant));

        gameService.deleteParticipant(GAME_ID, 7L, null);

        verify(participantRepo).delete(participant);
    }

    @Test
    @DisplayName("Eliminar un participante exige la contraseña en un juego protegido")
    void deleteParticipant_rejectsWrongPassword() {
        Game game = protectedGame(GAME_ID, false);
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));

        assertThrows(InvalidGamePasswordException.class,
                () -> gameService.deleteParticipant(GAME_ID, 7L, "no-es-la-buena"));
        assertThrows(InvalidGamePasswordException.class,
                () -> gameService.deleteParticipant(GAME_ID, 7L, null));

        verify(participantRepo, never()).findById(anyLong());
        verify(participantRepo, never()).delete(any(Participant.class));
    }

    @Test
    @DisplayName("La contraseña correcta permite eliminar un participante")
    void deleteParticipant_acceptsTheOrganizerPassword() {
        Game game = protectedGame(GAME_ID, false);
        Participant participant = participant(7L, "ana@test.com");
        participant.setGame(game);

        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findById(7L)).thenReturn(Optional.of(participant));

        gameService.deleteParticipant(GAME_ID, 7L, ADMIN_PASSWORD);

        verify(participantRepo).delete(participant);
    }

    @Test
    @DisplayName("No elimina participantes si el sorteo ya se hizo")
    void deleteParticipant_throwsWhenAssignmentsAreAlreadyDone() {
        Game game = game(GAME_ID, true);
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));

        assertThrows(AlreadyAssignedException.class,
                () -> gameService.deleteParticipant(GAME_ID, 7L, null));

        verify(participantRepo, never()).findById(anyLong());
        verify(participantRepo, never()).delete(any(Participant.class));
    }

    @Test
    @DisplayName("Eliminar un participante inexistente lanza ParticipantNotFoundException")
    void deleteParticipant_throwsWhenParticipantDoesNotExist() {
        Game game = game(GAME_ID, false);
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findById(7L)).thenReturn(Optional.empty());

        assertThrows(ParticipantNotFoundException.class,
                () -> gameService.deleteParticipant(GAME_ID, 7L, null));

        verify(participantRepo, never()).delete(any(Participant.class));
    }

    @Test
    @DisplayName("No se puede eliminar un participante de otro juego")
    void deleteParticipant_throwsWhenParticipantBelongsToAnotherGame() {
        Game game = game(GAME_ID, false);
        Participant participant = participant(7L, "ana@test.com");
        participant.setGame(game("OTHER999", false));

        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));
        when(participantRepo.findById(7L)).thenReturn(Optional.of(participant));

        assertThrows(ParticipantNotFoundException.class,
                () -> gameService.deleteParticipant(GAME_ID, 7L, null));

        verify(participantRepo, never()).delete(any(Participant.class));
    }

    @Test
    @DisplayName("Eliminar de un juego inexistente lanza GameNotFoundException")
    void deleteParticipant_throwsWhenGameDoesNotExist() {
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.empty());

        assertThrows(GameNotFoundException.class,
                () -> gameService.deleteParticipant(GAME_ID, 7L, null));

        verify(participantRepo, never()).findById(anyLong());
    }

    // ---------------------------------------------------------------
    // Delete game
    // ---------------------------------------------------------------

    @Test
    @DisplayName("La contraseña correcta permite borrar el juego completo")
    void deleteGame_removesProtectedGame() {
        Game game = protectedGame(GAME_ID, false);
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));

        gameService.deleteGame(GAME_ID, ADMIN_PASSWORD);

        verify(gameRepo).delete(game);
    }

    @Test
    @DisplayName("Borrar un juego exige la contraseña correcta")
    void deleteGame_rejectsWrongPassword() {
        Game game = protectedGame(GAME_ID, false);
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));

        assertThrows(InvalidGamePasswordException.class,
                () -> gameService.deleteGame(GAME_ID, "no-es-la-buena"));
        assertThrows(InvalidGamePasswordException.class,
                () -> gameService.deleteGame(GAME_ID, null));

        verify(gameRepo, never()).delete(any(Game.class));
    }

    @Test
    @DisplayName("Un juego antiguo sin contraseña se puede borrar")
    void deleteGame_allowsLegacyGameWithoutPassword() {
        Game game = game(GAME_ID, false);
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.of(game));

        gameService.deleteGame(GAME_ID, null);

        verify(gameRepo).delete(game);
    }

    @Test
    @DisplayName("Borrar un juego inexistente lanza GameNotFoundException")
    void deleteGame_throwsWhenGameDoesNotExist() {
        when(gameRepo.findById(GAME_ID)).thenReturn(Optional.empty());

        assertThrows(GameNotFoundException.class,
                () -> gameService.deleteGame(GAME_ID, null));

        verify(gameRepo, never()).delete(any(Game.class));
    }

    // ---------------------------------------------------------------
    // Add participant
    // ---------------------------------------------------------------

    @Test
    @DisplayName("Añadir un email ya confirmado lanza DuplicateEmailException")
    void addParticipant_throwsOnDuplicateConfirmedEmail() {
        when(gameRepo.findJoinStats(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.of(joinStats(false, 1, 1, 1)));

        ParticipantRequest request = new ParticipantRequest(
                "Ana", "ana@test.com", "Un libro");

        assertThrows(DuplicateEmailException.class,
                () -> gameService.addParticipant(GAME_ID, request));

        verify(participantRepo, never()).save(any(Participant.class));
        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("Una carrera al unirse devuelve ALREADY_PENDING en vez de un 500")
    void addParticipant_handlesConcurrentDuplicateInsert() {
        Game game = game(GAME_ID, false);
        when(gameRepo.findJoinStats(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.of(joinStats(false, 0, 0, 0)));
        when(gameRepo.getReferenceById(GAME_ID)).thenReturn(game);
        when(participantRepo.save(any(Participant.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate email"));

        JoinResult result = gameService.addParticipant(GAME_ID,
                new ParticipantRequest("Ana", "ana@test.com", null));

        assertEquals(JoinResult.Outcome.ALREADY_PENDING, result.outcome());
        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("Unirse a un juego inexistente lanza GameNotFoundException")
    void addParticipant_throwsWhenGameDoesNotExist() {
        when(gameRepo.findJoinStats(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.empty());

        ParticipantRequest request = new ParticipantRequest(
                "Ana", "ana@test.com", "Un libro");

        assertThrows(GameNotFoundException.class,
                () -> gameService.addParticipant(GAME_ID, request));

        verify(participantRepo, never()).save(any(Participant.class));
    }

    @Test
    @DisplayName("No se puede unir nadie después del sorteo")
    void addParticipant_throwsWhenDrawIsDone() {
        when(gameRepo.findJoinStats(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.of(joinStats(true, 0, 0, 0)));

        ParticipantRequest request = new ParticipantRequest(
                "Ana", "ana@test.com", "Un libro");

        assertThrows(AlreadyAssignedException.class,
                () -> gameService.addParticipant(GAME_ID, request));

        verify(participantRepo, never()).save(any(Participant.class));
    }

    @Test
    @DisplayName("Unirse guarda el participante sin confirmar y envía el enlace")
    void addParticipant_savesUnconfirmedParticipantAndSendsConfirmation() {
        Game game = game(GAME_ID, false);
        when(gameRepo.findJoinStats(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.of(joinStats(false, 0, 0, 0)));
        when(gameRepo.getReferenceById(GAME_ID)).thenReturn(game);
        when(emailService.sendJoinConfirmation(anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(true));

        ParticipantRequest request = new ParticipantRequest(
                "  Ana  ", "  Ana@Test.COM  ", "  Un libro  ");

        JoinResult result = gameService.addParticipant(" abc12345 ", request);

        assertEquals(JoinResult.Outcome.CONFIRMATION_SENT, result.outcome());
        verify(gameRepo).findJoinStats(GAME_ID, "ana@test.com");

        ArgumentCaptor<Participant> captor = ArgumentCaptor.forClass(Participant.class);
        verify(participantRepo, times(2)).save(captor.capture());

        Participant saved = captor.getAllValues().get(0);
        assertEquals("Ana", saved.getName());
        assertEquals("ana@test.com", saved.getEmail());
        assertEquals("Un libro", saved.getWishList());
        assertEquals(game, saved.getGame());
        assertFalse(saved.isEmailSent());
        assertFalse(saved.isConfirmed());
        assertNotNull(saved.getConfirmationToken());
        assertNotNull(saved.getConfirmationTokenExpiresAt());
        assertNotNull(saved.getConfirmationSentAt(), "Only a delivered email starts the cooldown");

        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendJoinConfirmation(
                eq("Ana"), eq("ana@test.com"), eq("Navidad en casa"), url.capture(),
                anyString());
        assertTrue(url.getValue().startsWith(FRONTEND_URL + "/confirmar?token="));
    }

    @Test
    @DisplayName("El idioma del navegador se guarda con el participante")
    void addParticipant_storesPreferredLanguage() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        try {
            Game game = game(GAME_ID, false);
            when(gameRepo.findJoinStats(GAME_ID, "ana@test.com"))
                    .thenReturn(Optional.of(joinStats(false, 0, 0, 0)));
            when(gameRepo.getReferenceById(GAME_ID)).thenReturn(game);
            when(emailService.sendJoinConfirmation(
                    anyString(), anyString(), anyString(), anyString(), anyString()))
                    .thenReturn(CompletableFuture.completedFuture(true));

            gameService.addParticipant(GAME_ID, new ParticipantRequest(
                    "Ana", "ana@test.com", null));

            ArgumentCaptor<Participant> captor = ArgumentCaptor.forClass(Participant.class);
            verify(participantRepo, times(2)).save(captor.capture());
            assertEquals("en", captor.getAllValues().get(0).getPreferredLanguage());
            verify(emailService).sendJoinConfirmation(
                    eq("Ana"), eq("ana@test.com"), eq("Navidad en casa"),
                    anyString(), eq("en"));
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    @DisplayName("Si el correo de confirmación falla, se informa al cliente")
    void addParticipant_reportsEmailFailure() {
        Game game = game(GAME_ID, false);
        when(gameRepo.findJoinStats(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.of(joinStats(false, 0, 0, 0)));
        when(gameRepo.getReferenceById(GAME_ID)).thenReturn(game);
        when(emailService.sendJoinConfirmation(anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(false));

        JoinResult result = gameService.addParticipant(GAME_ID, new ParticipantRequest(
                "Ana", "ana@test.com", null));

        assertEquals(JoinResult.Outcome.EMAIL_FAILED, result.outcome());
        // No cooldown: the participant can retry immediately.
        ArgumentCaptor<Participant> captor = ArgumentCaptor.forClass(Participant.class);
        verify(participantRepo).save(captor.capture());
        assertNull(captor.getValue().getConfirmationSentAt());
        assertNotNull(captor.getValue().getConfirmationToken());
    }

    @Test
    @DisplayName("Repetir el alta de un email sin confirmar reenvía el enlace")
    void addParticipant_resendsConfirmationForUnconfirmedEmail() {
        Participant existing = unconfirmedParticipant(7L, "ana@test.com");
        existing.setConfirmationToken("old-token");

        when(gameRepo.findJoinStats(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.of(joinStats(false, 1, 1, 0)));
        when(participantRepo.findByGameIdAndEmail(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.of(existing));
        when(emailService.sendJoinConfirmation(anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(true));

        JoinResult result = gameService.addParticipant(GAME_ID, new ParticipantRequest(
                "Ana Actualizada", "ana@test.com", "Otra lista"));

        assertEquals(JoinResult.Outcome.CONFIRMATION_SENT, result.outcome());
        assertEquals("Ana Actualizada", existing.getName());
        assertEquals("Otra lista", existing.getWishList());
        assertNotEquals("old-token", existing.getConfirmationToken());
        verify(participantRepo, never()).getReferenceById(any());
    }

    @Test
    @DisplayName("No se reenvía el enlace dos veces seguidas al mismo email")
    void addParticipant_respectsResendCooldown() {
        Participant existing = unconfirmedParticipant(7L, "ana@test.com");
        existing.setConfirmationSentAt(LocalDateTime.now());

        when(gameRepo.findJoinStats(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.of(joinStats(false, 1, 1, 0)));
        when(participantRepo.findByGameIdAndEmail(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.of(existing));

        JoinResult result = gameService.addParticipant(GAME_ID, new ParticipantRequest(
                "Ana", "ana@test.com", null));

        assertEquals(JoinResult.Outcome.ALREADY_PENDING, result.outcome());
        verifyNoInteractions(emailService);
        verify(participantRepo, never()).save(any(Participant.class));
    }

    @Test
    @DisplayName("No se pueden añadir más de 100 participantes por juego")
    void addParticipant_throwsWhenGameIsFull() {
        when(gameRepo.findJoinStats(GAME_ID, "ana@test.com"))
                .thenReturn(Optional.of(joinStats(false, 100, 0, 0)));

        ParticipantRequest request = new ParticipantRequest(
                "Ana", "ana@test.com", "Un libro");

        assertThrows(ParticipantLimitException.class,
                () -> gameService.addParticipant(GAME_ID, request));

        verify(participantRepo, never()).save(any(Participant.class));
    }

    // ---------------------------------------------------------------
    // Confirm participant (double opt-in)
    // ---------------------------------------------------------------

    @Test
    @DisplayName("El token válido confirma al participante")
    void confirmParticipant_marksItConfirmed() {
        Game game = game(GAME_ID, false);
        Participant participant = confirmedByToken(unconfirmedParticipant(7L, "ana@test.com"), game);
        when(participantRepo.findByConfirmationToken("token-123"))
                .thenReturn(Optional.of(participant));

        ConfirmationResult result = gameService.confirmParticipant("  token-123  ");

        assertTrue(participant.isConfirmed());
        assertEquals(GAME_ID, result.gameId());
        assertEquals("Navidad en casa", result.gameName());
        verify(participantRepo).save(participant);
    }

    @Test
    @DisplayName("Abrir dos veces el mismo enlace no da error")
    void confirmParticipant_isIdempotent() {
        Game game = game(GAME_ID, false);
        Participant participant = confirmedByToken(unconfirmedParticipant(7L, "ana@test.com"), game);
        participant.setConfirmed(true);
        participant.setConfirmationTokenExpiresAt(LocalDateTime.now().minusDays(1));
        when(participantRepo.findByConfirmationToken("token-123"))
                .thenReturn(Optional.of(participant));

        ConfirmationResult result = gameService.confirmParticipant("token-123");

        assertEquals(GAME_ID, result.gameId());
        verify(participantRepo, never()).save(any(Participant.class));
    }

    @Test
    @DisplayName("Un token desconocido no confirma a nadie")
    void confirmParticipant_rejectsUnknownToken() {
        when(participantRepo.findByConfirmationToken("nope")).thenReturn(Optional.empty());

        assertThrows(InvalidConfirmationTokenException.class,
                () -> gameService.confirmParticipant("nope"));

        verify(participantRepo, never()).save(any(Participant.class));
    }

    @Test
    @DisplayName("Un token caducado no confirma a nadie")
    void confirmParticipant_rejectsExpiredToken() {
        Game game = game(GAME_ID, false);
        Participant participant = confirmedByToken(unconfirmedParticipant(7L, "ana@test.com"), game);
        participant.setConfirmationTokenExpiresAt(LocalDateTime.now().minusMinutes(1));
        when(participantRepo.findByConfirmationToken("token-123"))
                .thenReturn(Optional.of(participant));

        assertThrows(InvalidConfirmationTokenException.class,
                () -> gameService.confirmParticipant("token-123"));

        assertFalse(participant.isConfirmed());
    }

    @Test
    @DisplayName("No se puede confirmar después del sorteo")
    void confirmParticipant_rejectsLateConfirmation() {
        Game game = game(GAME_ID, true);
        Participant participant = confirmedByToken(unconfirmedParticipant(7L, "ana@test.com"), game);
        when(participantRepo.findByConfirmationToken("token-123"))
                .thenReturn(Optional.of(participant));

        assertThrows(AlreadyAssignedException.class,
                () -> gameService.confirmParticipant("token-123"));

        assertFalse(participant.isConfirmed());
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    private static Game game(String id, boolean assignmentsDone) {
        Game game = new Game(id);
        game.setName("Navidad en casa");
        game.setMaxPrice(new BigDecimal("50"));
        game.setExchangeDate(EXCHANGE_DATE);
        game.setAssignmentsDone(assignmentsDone);
        return game;
    }

    private Game protectedGame(String id, boolean assignmentsDone) {
        Game game = game(id, assignmentsDone);
        game.setAdminPasswordHash(passwordEncoder.encode(ADMIN_PASSWORD));
        return game;
    }

    private static Participant participant(long id, String email) {
        Participant participant = new Participant();
        participant.setId(id);
        participant.setName("Participante " + id);
        participant.setEmail(email);
        return participant;
    }

    private static Participant unconfirmedParticipant(long id, String email) {
        Participant participant = participant(id, email);
        participant.setConfirmed(false);
        return participant;
    }

    private static Participant confirmedByToken(Participant participant, Game game) {
        participant.setGame(game);
        participant.setConfirmationToken("token-123");
        participant.setConfirmationTokenExpiresAt(LocalDateTime.now().plusHours(1));
        return participant;
    }

    private static GameJoinStats joinStats(boolean assignmentsDone,
                                           long total,
                                           long emailMatches,
                                           long confirmedMatches) {
        return new GameJoinStats(
                GAME_ID, "Navidad en casa", assignmentsDone, total, emailMatches, confirmedMatches);
    }
}
