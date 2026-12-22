package com.novasys.school.auth.service;

import com.novasys.school.auth.dto.IssuedToken;
import com.novasys.school.auth.dto.LoginRequest;
import com.novasys.school.auth.dto.LoginResponse;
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

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class AuthService {

    static final String EMAIL_IN_USE = "Email already in use";
    static final String INVALID_CREDENTIALS = "Invalid email or password";
    static final String ADMIN_USE_WEB_SIGN_IN = "Admin accounts must sign in on the admin web page.";
    static final int MAX_PASSWORD_BYTES = 72;
    static final String PASSWORD_TOO_LONG =
            "Password is too long: it must be at most 72 bytes (letters such as é count as 2 or more bytes).";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    /**
     * A hash of a random value, checked when the email is unknown. This makes an unknown email
     * take as long as a wrong password, so response times do not reveal which emails exist.
     */
    private final String unknownUserHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.unknownUserHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * Logs a PARENT or DRIVER in and returns a signed token. An unknown email and a wrong password
     * get the same 401 answer. Admins are refused (403) only after a correct password, so this
     * endpoint never tells a stranger that an email belongs to an admin.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        Optional<User> found = userRepository.findByEmailIgnoreCase(email);

        if (found.isEmpty()) {
            passwordEncoder.matches(request.getPassword(), unknownUserHash);
            throw new AuthException(INVALID_CREDENTIALS, HttpStatus.UNAUTHORIZED);
        }

        User user = found.get();
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new AuthException(INVALID_CREDENTIALS, HttpStatus.UNAUTHORIZED);
        }

        if (user.getRole() == Role.ADMIN) {
            throw new AuthException(ADMIN_USE_WEB_SIGN_IN, HttpStatus.FORBIDDEN);
        }

        IssuedToken issued = jwtService.createToken(user);
        log.info("Issued login token for {} account with id {}.", user.getRole(), user.getId());
        return LoginResponse.of(issued, user);
    }

    /**
     * Creates a PARENT or DRIVER account. The email is stored in lowercase,
     * like AdminAccountInitializer does, and the password is stored only as a BCrypt hash.
     */
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        Role role = parseSelfServiceRole(request.getRole());
        // BCrypt accepts at most 72 bytes. Letters such as é take 2 or more bytes each,
        // so the 72-character limit on RegisterRequest alone is not enough.
        if (request.getPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AuthException(PASSWORD_TOO_LONG, HttpStatus.BAD_REQUEST);
        }
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new AuthException(EMAIL_IN_USE, HttpStatus.CONFLICT);
        }

        User user = User.builder()
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .phone(request.getPhone() == null || request.getPhone().isBlank() ? null : request.getPhone().strip())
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
