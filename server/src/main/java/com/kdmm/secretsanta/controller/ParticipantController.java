package com.kdmm.secretsanta.controller;

import com.kdmm.secretsanta.dto.ConfirmationRequest;
import com.kdmm.secretsanta.dto.ConfirmationResult;
import com.kdmm.secretsanta.service.GameService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/participants")
public class ParticipantController {

    private final GameService gameService;

    public ParticipantController(GameService gameService) {
        this.gameService = gameService;
    }

    /**
     * Confirms a participant from the token in the double opt-in email. The
     * link in the email opens a frontend page, which calls this endpoint so the
     * token is not exposed in server logs as part of a GET.
     */
    @PostMapping("/confirm")
    public ResponseEntity<ConfirmationResult> confirm(
            @Valid @RequestBody ConfirmationRequest request) {
        return ResponseEntity.ok(gameService.confirmParticipant(request.token()));
    }
}
