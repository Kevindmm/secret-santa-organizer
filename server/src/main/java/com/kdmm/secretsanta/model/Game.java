package com.kdmm.secretsanta.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
public class Game {
    @Id
    private String id;

    private String name;
    private BigDecimal maxPrice;
    private LocalDate exchangeDate;

    @OneToMany(mappedBy = "game", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<Participant> participants = new ArrayList<>();

    private boolean assignmentsDone = false;

    /**
     * BCrypt hash of the organizer password. Null on games created before the
     * password existed; those games keep working without one.
     */
    private String adminPasswordHash;

    /**
     * Address that created the game. It is the only recovery channel: there
     * are no accounts, so proving ownership means receiving the reset link.
     * Null on legacy games, which therefore cannot use password recovery.
     */
    @Column(length = 255)
    private String ownerEmail;

    /** SHA-256 hash of the current reset token; the token itself is never stored. */
    @Column(length = 64)
    private String passwordResetTokenHash;
    private LocalDateTime passwordResetExpiresAt;
    /** Used to enforce the resend cooldown and avoid mailbox flooding. */
    private LocalDateTime passwordResetSentAt;

    public Game() {}

    public Game(String id) {
        this.id = id;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public BigDecimal getMaxPrice() { return maxPrice; }
    public void setMaxPrice(BigDecimal maxPrice) { this.maxPrice = maxPrice; }

    public LocalDate getExchangeDate() { return exchangeDate; }
    public void setExchangeDate(LocalDate exchangeDate) { this.exchangeDate = exchangeDate; }

    public List<Participant> getParticipants() { return participants; }
    public void setParticipants(List<Participant> participants) { this.participants = participants; }

    public boolean isAssignmentsDone() { return assignmentsDone; }
    public void setAssignmentsDone(boolean assignmentsDone) { this.assignmentsDone = assignmentsDone; }

    public String getAdminPasswordHash() { return adminPasswordHash; }
    public void setAdminPasswordHash(String adminPasswordHash) {
        this.adminPasswordHash = adminPasswordHash;
    }

    public String getOwnerEmail() { return ownerEmail; }
    public void setOwnerEmail(String ownerEmail) { this.ownerEmail = ownerEmail; }

    public String getPasswordResetTokenHash() { return passwordResetTokenHash; }
    public void setPasswordResetTokenHash(String passwordResetTokenHash) {
        this.passwordResetTokenHash = passwordResetTokenHash;
    }

    public LocalDateTime getPasswordResetExpiresAt() { return passwordResetExpiresAt; }
    public void setPasswordResetExpiresAt(LocalDateTime passwordResetExpiresAt) {
        this.passwordResetExpiresAt = passwordResetExpiresAt;
    }

    public LocalDateTime getPasswordResetSentAt() { return passwordResetSentAt; }
    public void setPasswordResetSentAt(LocalDateTime passwordResetSentAt) {
        this.passwordResetSentAt = passwordResetSentAt;
    }
}