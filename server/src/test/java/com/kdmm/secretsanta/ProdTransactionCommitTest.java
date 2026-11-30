package com.kdmm.secretsanta;

import com.kdmm.secretsanta.model.Game;
import com.kdmm.secretsanta.repository.GameRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boots the production profile against H2 and commits a real transaction.
 * Hibernate is told that the pool disables auto-commit, so this fails with
 * "Cannot commit when autoCommit is enabled" if Hikari stops doing it.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:prodcommit;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.sql.init.mode=never"
        })
@ActiveProfiles("prod")
class ProdTransactionCommitTest {

    @Autowired
    private GameRepository gameRepo;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private DataSource dataSource;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void commitWorksWithTheProductionPoolSettings() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Game game = new Game("PROD0001");
            game.setName("Prod commit");
            gameRepo.save(game);
        });

        assertTrue(gameRepo.findById("PROD0001").isPresent());
    }

    @Test
    void poolHandsOutConnectionsWithAutocommitDisabled() throws Exception {
        // Hibernate skips its own setAutoCommit(false) because the production
        // profile sets provider_disables_autocommit. The pool must honour it,
        // otherwise PostgreSQL rejects every commit.
        try (Connection connection = dataSource.getConnection()) {
            assertFalse(connection.getAutoCommit());
        }
    }
}
