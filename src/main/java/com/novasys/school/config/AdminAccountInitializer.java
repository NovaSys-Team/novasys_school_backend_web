package com.novasys.school.config;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Creates the first admin account at startup from the novasys.admin.email and
 * novasys.admin.password settings (environment variables NOVASYS_ADMIN_EMAIL and
 * NOVASYS_ADMIN_PASSWORD). An existing account is never changed. The password is never logged.
 */
@Slf4j
@Component
public class AdminAccountInitializer implements ApplicationRunner {

    static final int MIN_PASSWORD_LENGTH = 8;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminAccountInitializer(UserRepository userRepository,
                                   PasswordEncoder passwordEncoder,
                                   @Value("${novasys.admin.email:}") String email,
                                   @Value("${novasys.admin.password:}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            log.info("No admin account is configured: set NOVASYS_ADMIN_EMAIL and NOVASYS_ADMIN_PASSWORD to create one.");
            return;
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            boolean isAdmin = userRepository.findByEmailIgnoreCaseAndRole(normalizedEmail, Role.ADMIN).isPresent();
            if (isAdmin) {
                log.info("Admin account {} already exists; nothing changed.", normalizedEmail);
            } else {
                log.warn("A non-admin user already uses {}; no admin account was created and that user was not changed.",
                        normalizedEmail);
            }
            return;
        }

        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("NOVASYS_ADMIN_PASSWORD must be at least " + MIN_PASSWORD_LENGTH
                    + " characters long; no admin account was created.");
        }

        userRepository.save(User.builder()
                .email(normalizedEmail)
                .password(passwordEncoder.encode(password))
                .fullName("NovaSys Admin")
                .role(Role.ADMIN)
                .build());
        log.info("Created admin account {}.", normalizedEmail);
    }
}
