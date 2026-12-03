package com.kdmm.secretsanta.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Password encoder that combines an application-wide pepper with BCrypt.
 *
 * <p>The raw password never leaves the backend. It is first mixed with the
 * pepper using HMAC-SHA256 and the result is Base64-encoded. That intermediate
 * value is always 44 ASCII characters, so BCrypt's 72-byte input limit is no
 * longer a constraint. BCrypt still generates a random salt for every hash.
 *
 * <p>Hashes are stored as {@code version:bcryptHash}, for example
 * {@code v1:$2a$12$...}. The version identifies which pepper was used, which
 * makes rotation possible: keep the new pepper as the current one and register
 * the old pepper as a previous version until every hash has been upgraded.
 *
 * <p>Hashes created before the pepper existed have no version prefix. They are
 * still accepted by falling back to plain BCrypt, and
 * {@link #upgradeEncoding(String)} reports that they should be re-hashed.
 */
public class PepperedPasswordEncoder implements PasswordEncoder {

    private static final Logger log = LoggerFactory.getLogger(PepperedPasswordEncoder.class);

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Pattern VERSION_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,32}");
    private static final int MIN_PEPPER_LENGTH = 32;
    private static final int MIN_COST = 4;
    private static final int MAX_COST = 31;

    private final BCryptPasswordEncoder bcrypt;
    private final int cost;
    private final String currentVersion;
    private final Map<String, byte[]> peppers;

    public PepperedPasswordEncoder(String currentVersion,
                                   String currentPepper,
                                   Map<String, String> previousPeppers,
                                   int cost) {
        this.cost = validateCost(cost);
        this.currentVersion = validateVersion(currentVersion);
        this.bcrypt = new BCryptPasswordEncoder(this.cost);

        Map<String, byte[]> registered = new LinkedHashMap<>();
        registered.put(this.currentVersion, pepperBytes(this.currentVersion, currentPepper));
        if (previousPeppers != null) {
            for (Map.Entry<String, String> entry : previousPeppers.entrySet()) {
                String version = validateVersion(entry.getKey());
                if (version.equals(this.currentVersion)) {
                    throw new IllegalStateException(
                            "A previous pepper cannot reuse the current version: " + version);
                }
                registered.put(version, pepperBytes(version, entry.getValue()));
            }
        }
        this.peppers = Map.copyOf(registered);
    }

    /**
     * Builds the encoder from the comma-separated {@code version:pepper}
     * pairs used by the configuration file.
     */
    public static PepperedPasswordEncoder fromConfig(String pepper,
                                                     String version,
                                                     String previousPeppers,
                                                     int cost) {
        return new PepperedPasswordEncoder(version, pepper, parsePreviousPeppers(previousPeppers), cost);
    }

    @Override
    public String encode(CharSequence rawPassword) {
        String hash = bcrypt.encode(applyPepper(rawPassword, peppers.get(currentVersion)));
        return currentVersion + ":" + hash;
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null || encodedPassword.isBlank()) {
            return false;
        }

        int separator = encodedPassword.indexOf(':');
        if (separator < 0) {
            // Legacy hash created before the pepper was introduced.
            return bcrypt.matches(rawPassword, encodedPassword);
        }

        String version = encodedPassword.substring(0, separator);
        String hash = encodedPassword.substring(separator + 1);
        byte[] pepper = peppers.get(version);
        if (pepper == null) {
            log.warn("Password hash uses an unknown pepper version '{}'; rejecting it", version);
            return false;
        }
        return bcrypt.matches(applyPepper(rawPassword, pepper), hash);
    }

    /**
     * {@code true} for unversioned legacy hashes, for hashes made with an
     * older pepper, or for hashes whose BCrypt cost is below the current one.
     * Callers can then re-encode the password after a successful match.
     */
    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        if (encodedPassword == null || encodedPassword.isBlank()) {
            return false;
        }

        int separator = encodedPassword.indexOf(':');
        if (separator < 0) {
            return true;
        }

        String version = encodedPassword.substring(0, separator);
        String hash = encodedPassword.substring(separator + 1);
        return !version.equals(currentVersion) || bcrypt.upgradeEncoding(hash);
    }

    public String currentVersion() {
        return currentVersion;
    }

    public int cost() {
        return cost;
    }

    private static String applyPepper(CharSequence rawPassword, byte[] pepper) {
        if (rawPassword == null) {
            throw new IllegalArgumentException("rawPassword cannot be null");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(pepper, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(rawPassword.toString().getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    private static byte[] pepperBytes(String version, String pepper) {
        if (pepper == null || pepper.length() < MIN_PEPPER_LENGTH) {
            throw new IllegalStateException(
                    "Password pepper '" + version + "' must be at least " + MIN_PEPPER_LENGTH
                            + " characters. Set PASSWORD_PEPPER to a random secret.");
        }
        return pepper.getBytes(StandardCharsets.UTF_8);
    }

    private static int validateCost(int cost) {
        if (cost < MIN_COST || cost > MAX_COST) {
            throw new IllegalStateException(
                    "Password BCrypt cost must be between " + MIN_COST + " and " + MAX_COST
                            + "; received " + cost);
        }
        return cost;
    }

    private static String validateVersion(String version) {
        String normalized = version == null ? "" : version.trim();
        if (!VERSION_PATTERN.matcher(normalized).matches()) {
            throw new IllegalStateException(
                    "Password pepper version must match " + VERSION_PATTERN.pattern()
                            + "; received '" + normalized + "'");
        }
        return normalized;
    }

    private static Map<String, String> parsePreviousPeppers(String previousPeppers) {
        Map<String, String> parsed = new LinkedHashMap<>();
        if (previousPeppers == null || previousPeppers.isBlank()) {
            return parsed;
        }

        for (String entry : previousPeppers.split(",")) {
            String trimmed = entry.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int separator = trimmed.indexOf(':');
            if (separator <= 0 || separator == trimmed.length() - 1) {
                throw new IllegalStateException(
                        "PASSWORD_PEPPER_PREVIOUS must use the format version:pepper,version:pepper");
            }
            parsed.put(trimmed.substring(0, separator).trim(), trimmed.substring(separator + 1));
        }
        return parsed;
    }
}
