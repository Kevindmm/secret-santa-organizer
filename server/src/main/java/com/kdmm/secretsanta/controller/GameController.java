package com.kdmm.secretsanta.controller;

import com.kdmm.secretsanta.dto.AssignmentResult;
import com.kdmm.secretsanta.dto.GameRequest;
import com.kdmm.secretsanta.dto.GameStatsDTO;
import com.kdmm.secretsanta.dto.JoinResult;
import com.kdmm.secretsanta.dto.ParticipantListResponse;
import com.kdmm.secretsanta.dto.ParticipantRequest;
import com.kdmm.secretsanta.dto.PasswordResetRequest;
import com.kdmm.secretsanta.service.GameService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/games")
public class GameController {

    private static final String GAME_PASSWORD_HEADER = "X-Game-Password";

    private final GameService gameService;

    public GameController(GameService gameService) {
        this.gameService = gameService;
    }

    @GetMapping
    public ResponseEntity<GameStatsDTO> getStats() {
        return ResponseEntity.ok(gameService.getStats());
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> createGame(@Valid @RequestBody GameRequest request) {
        String gameId = gameService.createGame(request);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("gameId", gameId));
    }

    @PostMapping("/{gameId}/participants")
    public ResponseEntity<JoinResult> joinGame(
            @PathVariable String gameId,
            @Valid @RequestBody ParticipantRequest request) {
        return ResponseEntity.ok(gameService.addParticipant(gameId, request));
    }

    @PostMapping("/{gameId}/assign")
    public ResponseEntity<AssignmentResult> assignSecretSantas(
            @PathVariable String gameId,
            @RequestHeader(value = GAME_PASSWORD_HEADER, required = false) String adminPassword) {
        return ResponseEntity.ok(gameService.assignSecretSantas(gameId, adminPassword));
    }

    @GetMapping("/{gameCode}/participants")
    public ResponseEntity<ParticipantListResponse> getParticipants(@PathVariable String gameCode) {
        return ResponseEntity.ok(gameService.getParticipants(gameCode));
    }

    /**
     * Always answers 202 without a body: the same response is returned for a
     * missing game, a wrong address and a successful request, so this endpoint
     * cannot be used to enumerate games or owners.
     */
    @PostMapping("/{gameId}/password-reset")
    public ResponseEntity<Void> requestPasswordReset(
            @PathVariable String gameId,
            @Valid @RequestBody PasswordResetRequest request) {
        gameService.requestPasswordReset(gameId, request.email());
        return ResponseEntity.accepted().build();
    }

    @DeleteMapping("/{gameId}/participants/{participantId}")
    public ResponseEntity<Void> deleteParticipant(
            @PathVariable String gameId,
            @PathVariable Long participantId,
            @RequestHeader(value = GAME_PASSWORD_HEADER, required = false) String adminPassword) {
        gameService.deleteParticipant(gameId, participantId, adminPassword);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{gameId}")
    public ResponseEntity<Void> deleteGame(
            @PathVariable String gameId,
            @RequestHeader(value = GAME_PASSWORD_HEADER, required = false) String adminPassword) {
        gameService.deleteGame(gameId, adminPassword);
        return ResponseEntity.noContent().build();
    }
}
