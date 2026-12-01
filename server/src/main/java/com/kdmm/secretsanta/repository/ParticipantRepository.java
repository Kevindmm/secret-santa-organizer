package com.kdmm.secretsanta.repository;

import com.kdmm.secretsanta.model.Participant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ParticipantRepository extends JpaRepository<Participant, Long> {
    List<Participant> findByGameId(String gameId);

    Optional<Participant> findByGameIdAndEmail(String gameId, String email);

    Optional<Participant> findByConfirmationToken(String confirmationToken);
}
