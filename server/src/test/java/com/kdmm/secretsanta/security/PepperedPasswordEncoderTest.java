package com.kdmm.secretsanta.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PepperedPasswordEncoderTest {

    private static final String PEPPER =
            "test-only-pepper-0123456789abcdef0123456789abcdef";
    private static final String OLD_PEPPER =
            "old-only-pepper-0123456789abcdef0123456789abcdef";
    private static final String PASSWORD = "santa-2026";

    @Test
    @DisplayName("el hash guarda la versión y valida la contraseña original")
    void encodeUsesVersionPrefixAndMatches() {
        PepperedPasswordEncoder encoder = new PepperedPasswordEncoder("v1", PEPPER, Map.of(), 4);

        String hash = encoder.encode(PASSWORD);

        assertTrue(hash.startsWith("v1:$2"));
        assertTrue(encoder.matches(PASSWORD, hash));
        assertFalse(encoder.matches("wrong-password", hash));
    }

    @Test
    @DisplayName("cada hash usa un salt BCrypt distinto")
    void eachHashHasItsOwnSalt() {
        PepperedPasswordEncoder encoder = new PepperedPasswordEncoder("v1", PEPPER, Map.of(), 4);

        assertNotEquals(encoder.encode(PASSWORD), encoder.encode(PASSWORD));
    }

    @Test
    @DisplayName("los hashes antiguos sin pepper siguen siendo válidos y se marcan para migrar")
    void legacyHashStillMatchesAndNeedsUpgrade() {
        String legacyHash = new BCryptPasswordEncoder(4).encode(PASSWORD);
        PepperedPasswordEncoder encoder = new PepperedPasswordEncoder("v1", PEPPER, Map.of(), 4);

        assertTrue(encoder.matches(PASSWORD, legacyHash));
        assertTrue(encoder.upgradeEncoding(legacyHash));
    }

    @Test
    @DisplayName("tras rotar el pepper, la versión anterior sigue validando")
    void previousPepperVersionStillValidates() {
        PepperedPasswordEncoder oldEncoder = new PepperedPasswordEncoder("v1", OLD_PEPPER, Map.of(), 4);
        String oldHash = oldEncoder.encode(PASSWORD);

        PepperedPasswordEncoder current =
                new PepperedPasswordEncoder("v2", PEPPER, Map.of("v1", OLD_PEPPER), 4);

        assertTrue(current.matches(PASSWORD, oldHash));
        assertTrue(current.upgradeEncoding(oldHash));
        assertFalse(current.upgradeEncoding(current.encode(PASSWORD)));
    }

    @Test
    @DisplayName("una versión de pepper desconocida no valida")
    void unknownVersionDoesNotMatch() {
        PepperedPasswordEncoder original = new PepperedPasswordEncoder("v1", PEPPER, Map.of(), 4);
        PepperedPasswordEncoder other = new PepperedPasswordEncoder("v2", OLD_PEPPER, Map.of(), 4);

        assertFalse(other.matches(PASSWORD, original.encode(PASSWORD)));
    }

    @Test
    @DisplayName("rechaza peppers cortos y costes fuera de rango")
    void rejectsInvalidConfiguration() {
        assertThrows(IllegalStateException.class,
                () -> new PepperedPasswordEncoder("v1", "short", Map.of(), 4));
        assertThrows(IllegalStateException.class,
                () -> new PepperedPasswordEncoder("v1", PEPPER, Map.of(), 3));
        assertThrows(IllegalStateException.class,
                () -> new PepperedPasswordEncoder("v1", PEPPER, Map.of(), 32));
        assertThrows(IllegalStateException.class,
                () -> new PepperedPasswordEncoder("bad version!", PEPPER, Map.of(), 4));
    }

    @Test
    @DisplayName("parsea la lista de peppers anteriores de la configuración")
    void parsesPreviousPepperConfiguration() {
        PepperedPasswordEncoder current =
                PepperedPasswordEncoder.fromConfig(PEPPER, "v2", "v1:" + OLD_PEPPER, 4);
        String oldHash = new PepperedPasswordEncoder("v1", OLD_PEPPER, Map.of(), 4).encode(PASSWORD);

        assertTrue(current.matches(PASSWORD, oldHash));
        assertEquals("v2", current.currentVersion());
        assertEquals(4, current.cost());
    }
}
