package com.kdmm.secretsanta.config;

import com.kdmm.secretsanta.security.PepperedPasswordEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class PasswordConfig {

    private static final Logger log = LoggerFactory.getLogger(PasswordConfig.class);

    /**
     * BCrypt stays deliberately slow. The pepper is a secret that never
     * reaches the browser or the database; losing it makes the stored hashes
     * useless, so it must be backed up like any other production secret.
     */
    @Bean
    public PasswordEncoder passwordEncoder(
            @Value("${app.security.password.pepper:}") String pepper,
            @Value("${app.security.password.version:v1}") String version,
            @Value("${app.security.password.previous-peppers:}") String previousPeppers,
            @Value("${app.security.password.bcrypt-cost:12}") int cost) {
        PepperedPasswordEncoder encoder =
                PepperedPasswordEncoder.fromConfig(pepper, version, previousPeppers, cost);
        log.info("Password hashing: BCrypt cost {}, pepper version {}",
                encoder.cost(), encoder.currentVersion());
        return encoder;
    }
}
