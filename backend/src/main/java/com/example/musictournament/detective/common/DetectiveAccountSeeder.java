package com.example.musictournament.detective.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class DetectiveAccountSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DetectiveAccountSeeder.class);

    private final DetectiveAccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final DetectiveProperties properties;

    public DetectiveAccountSeeder(
            DetectiveAccountRepository accountRepository,
            PasswordEncoder passwordEncoder,
            DetectiveProperties properties
    ) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    public void run(String... args) {
        if (!properties.getSeed().isEnabled()) {
            return;
        }
        seedIfMissing("studio-admin", "studio-admin@ckat.local", "Case Studio Admin",
                properties.getSeed().getAdminPassword(), DetectiveRole.ADMIN);
        seedIfMissing("case-reviewer", "reviewer@ckat.local", "Case Reviewer",
                properties.getSeed().getReviewerPassword(), DetectiveRole.REVIEWER);
        seedIfMissing("sealed-custodian", "custodian@ckat.local", "Sealed Vault Custodian",
                properties.getSeed().getCustodianPassword(), DetectiveRole.CUSTODIAN);
        seedIfMissing("detective-player", "player@ckat.local", "Detective Player",
                properties.getSeed().getPlayerPassword(), DetectiveRole.PLAYER);
    }

    private void seedIfMissing(String username, String email, String displayName, String rawPassword, DetectiveRole role) {
        if (rawPassword == null || rawPassword.isBlank()) {
            return;
        }
        if (accountRepository.findByUsernameIgnoreCase(username).isPresent()) {
            return;
        }
        DetectiveAccount account = new DetectiveAccount(
                username,
                email,
                displayName,
                passwordEncoder.encode(rawPassword),
                role
        );
        accountRepository.save(account);
        log.info("Seeded Detective account '{}' with role {}", username, role);
    }
}
