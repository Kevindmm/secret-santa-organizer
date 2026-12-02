package com.kdmm.secretsanta.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(
        name = "ux_participant_game_email",
        columnNames = {"game_id", "email"}))
public class Participant {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String email;
    private String wishList;

    /**
     * Language chosen in the browser when the participant joined. Used for the
     * confirmation and assignment emails; legacy rows are null and fall back to
     * Spanish.
     */
    @Column(length = 8)
    private String preferredLanguage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "game_id")
    private Game game;

    private String assignedToEmail;  // Only this field
    private boolean emailSent = false;

    /**
     * True when the address has been proven with the confirmation email.
     * Defaults to true so rows created before double opt-in (and participants
     * built in tests) keep participating in the draw. New joins set it to
     * false explicitly.
     */
    private boolean confirmed = true;

    /** Single-use secret sent in the confirmation link. */
    private String confirmationToken;
    private LocalDateTime confirmationSentAt;
    private LocalDateTime confirmationTokenExpiresAt;

    public Participant() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getWishList() { return wishList; }
    public void setWishList(String wishList) { this.wishList = wishList; }

    public String getPreferredLanguage() { return preferredLanguage; }
    public void setPreferredLanguage(String preferredLanguage) {
        this.preferredLanguage = preferredLanguage;
    }

    public Game getGame() { return game; }
    public void setGame(Game game) { this.game = game; }

    public String getAssignedToEmail() { return assignedToEmail; }
    public void setAssignedToEmail(String assignedToEmail) {
        this.assignedToEmail = assignedToEmail;
    }

    public boolean isEmailSent() { return emailSent; }
    public void setEmailSent(boolean emailSent) { this.emailSent = emailSent; }

    public boolean isConfirmed() { return confirmed; }
    public void setConfirmed(boolean confirmed) { this.confirmed = confirmed; }

    public String getConfirmationToken() { return confirmationToken; }
    public void setConfirmationToken(String confirmationToken) {
        this.confirmationToken = confirmationToken;
    }

    public LocalDateTime getConfirmationSentAt() { return confirmationSentAt; }
    public void setConfirmationSentAt(LocalDateTime confirmationSentAt) {
        this.confirmationSentAt = confirmationSentAt;
    }

    public LocalDateTime getConfirmationTokenExpiresAt() {
        return confirmationTokenExpiresAt;
    }

    public void setConfirmationTokenExpiresAt(LocalDateTime confirmationTokenExpiresAt) {
        this.confirmationTokenExpiresAt = confirmationTokenExpiresAt;
    }

    // helper
    public boolean isAssigned() {
        return assignedToEmail != null && !assignedToEmail.trim().isEmpty();
    }
}