package com.kdmm.secretsanta.repository;

import com.kdmm.secretsanta.model.Participant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ParticipantRepository extends JpaRepository<Participant, Long> {
    List<Participant> findByGameId(String gameId);

    Optional<Participant> findByGameIdAndEmail(String gameId, String email);

    Optional<Participant> findByConfirmationToken(String confirmationToken);

    /**
     * Removes addresses that never confirmed and whose link expired before the
     * cutoff. Confirmed participants and legacy rows without an expiry are kept.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from Participant p
            where p.confirmed = false
              and p.confirmationTokenExpiresAt is not null
              and p.confirmationTokenExpiresAt < :cutoff
            """)
    int deleteUnconfirmedExpiredBefore(@Param("cutoff") LocalDateTime cutoff);
}
