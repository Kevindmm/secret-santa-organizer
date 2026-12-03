package com.kdmm.secretsanta.controller;

import com.kdmm.secretsanta.dto.PasswordResetConfirmRequest;
import com.kdmm.secretsanta.service.GameService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/password-reset")
public class PasswordResetController {

    private final GameService gameService;

    public PasswordResetController(GameService gameService) {
        this.gameService = gameService;
    }

    @PostMapping("/confirm")
    public ResponseEntity<Void> confirm(@Valid @RequestBody PasswordResetConfirmRequest request) {
        gameService.confirmPasswordReset(request.token(), request.newPassword());
        return ResponseEntity.noContent().build();
    }
}
