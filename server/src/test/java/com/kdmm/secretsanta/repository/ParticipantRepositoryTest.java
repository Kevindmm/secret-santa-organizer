package com.kdmm.secretsanta.repository;

import com.kdmm.secretsanta.model.Game;
import com.kdmm.secretsanta.model.Participant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Runs the custom queries and constraints against H2 (PostgreSQL
 * compatibility mode) so a broken mapping fails here instead of at runtime.
 */
@DataJpaTest
class ParticipantRepositoryTest {

    @Autowired
    private ParticipantRepository participantRepo;

    @Autowired
    private GameRepository gameRepo;

    @Test
    void uniqueConstraint_blocksDuplicateEmailInTheSameGame() {
        Game first = gameRepo.save(game("AAA11111"));
        Game second = gameRepo.save(game("BBB22222"));

        participantRepo.saveAndFlush(participant(first, "ana@test.com"));
        // The same address may join a different exchange.
        participantRepo.saveAndFlush(participant(second, "ana@test.com"));

        assertThrows(DataIntegrityViolationException.class,
                () -> participantRepo.saveAndFlush(participant(first, "ana@test.com")));
    }

    private static Game game(String id) {
        Game game = new Game(id);
        game.setName("Navidad en casa");
        return game;
    }

    private static Participant participant(Game game, String email) {
        Participant participant = new Participant();
        participant.setName("Ana");
        participant.setEmail(email);
        participant.setWishList("Un libro");
        participant.setGame(game);
        participant.setEmailSent(false);
        return participant;
    }
}
