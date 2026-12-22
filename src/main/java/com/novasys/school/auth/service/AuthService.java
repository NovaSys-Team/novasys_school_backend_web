package com.novasys.school.auth.service;

import com.novasys.school.auth.dto.RegisterRequest;
import com.novasys.school.auth.dto.RegisterResponse;
import com.novasys.school.auth.exception.AuthException;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Slf4j
public class AuthService {

    static final String EMAIL_IN_USE = "Email already in use";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Creates a PARENT or DRIVER account. The email is stored in lowercase,
     * like AdminAccountInitializer does, and the password is stored only as a BCrypt hash.
     */
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        Role role = parseSelfServiceRole(request.getRole());
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new AuthException(EMAIL_IN_USE, HttpStatus.CONFLICT);
        }

        User user = User.builder()
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .phone(request.getPhone().trim())
                .role(role)
                .build();

        User saved;
        try {
            // saveAndFlush so the unique-email rule is checked here: this catches
            // the rare case where two sign-ups with the same email arrive at once.
            saved = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new AuthException(EMAIL_IN_USE, HttpStatus.CONFLICT);
        }

        log.info("Registered new {} account with id {}.", saved.getRole(), saved.getId());
        return RegisterResponse.from(saved);
    }

    /** Only PARENT and DRIVER may sign up themselves. ADMIN accounts are never created here. */
    private Role parseSelfServiceRole(String rawRole) {
        String value = rawRole.trim().toUpperCase(Locale.ROOT);
        if (value.equals(Role.ADMIN.name())) {
            throw new AuthException("ADMIN accounts cannot be registered. Role must be PARENT or DRIVER.",
                    HttpStatus.FORBIDDEN);
        }
        if (value.equals(Role.PARENT.name())) {
            return Role.PARENT;
        }
        if (value.equals(Role.DRIVER.name())) {
            return Role.DRIVER;
        }
        throw new AuthException("Role must be PARENT or DRIVER.", HttpStatus.BAD_REQUEST);
    }
}
