package com.novasys.school.auth.service;

import com.novasys.school.auth.dto.GoogleRoleRequiredResponse;
import com.novasys.school.auth.dto.GoogleSignInRequest;
import com.novasys.school.auth.dto.GoogleSignInResult;
import com.novasys.school.auth.dto.IssuedToken;
import com.novasys.school.auth.dto.LoginRequest;
import com.novasys.school.auth.dto.LoginResponse;
import com.novasys.school.auth.dto.LogoutRequest;
import com.novasys.school.auth.dto.RefreshRequest;
import com.novasys.school.auth.dto.RegisterRequest;
import com.novasys.school.auth.dto.RegisterResponse;
import com.novasys.school.auth.dto.TokenPair;
import com.novasys.school.auth.exception.AuthException;
import com.novasys.school.auth.service.GoogleIdTokenChecker.GoogleIdentity;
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
import java.security.SecureRandom;
import java.util.Base64;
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
    /** Sizes of the users.email and users.full_name columns. */
    static final int MAX_EMAIL_LENGTH = 160;
    static final int MAX_NAME_LENGTH = 160;
    static final String EMAIL_TOO_LONG = "Email must be at most " + MAX_EMAIL_LENGTH + " characters";
    /** Random bytes behind the password hash of a Google account (see unusablePasswordHash). */
    static final int UNUSABLE_PASSWORD_BYTES = 32;
    static final String PASSWORD_TOO_LONG =
            "Password is too long: it must be at most 72 bytes (letters such as é count as 2 or more bytes).";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final GoogleIdTokenChecker googleIdTokenChecker;
    private final EmailVerificationService emailVerificationService;
    private final SecureRandom random = new SecureRandom();
    /**
     * A hash of a random value, checked when the email is unknown. This makes an unknown email
     * take as long as a wrong password, so response times do not reveal which emails exist.
     */
    private final String unknownUserHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService,
                       RefreshTokenService refreshTokenService,
                       GoogleIdTokenChecker googleIdTokenChecker,
                       EmailVerificationService emailVerificationService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.googleIdTokenChecker = googleIdTokenChecker;
        this.emailVerificationService = emailVerificationService;
        this.unknownUserHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * Logs a PARENT or DRIVER in and returns a signed token. An unknown email and a wrong password
     * get the same 401 answer. Admins are refused (403) only after a correct password, so this
     * endpoint never tells a stranger that an email belongs to an admin.
     *
     * <p>Not readOnly: a successful login also stores a refresh token row for this device.
     */
    @Transactional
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
        IssuedToken refresh = refreshTokenService.issue(user);
        log.info("Issued login token for {} account with id {}.", user.getRole(), user.getId());
        return LoginResponse.of(issued, refresh, user);
    }

    /**
     * Creates a PARENT or DRIVER account. The email is stored in lowercase,
     * like AdminAccountInitializer does, and the password is stored only as a BCrypt hash.
     * The email must have been verified with a code (POST /api/auth/verify-code) in the last
     * 30 minutes; that verification is used up, and the account is marked email_verified.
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

        // The email must have been verified with a code in the last 30 minutes, and that
        // verification is used up here. Checked before "Email already in use", so someone
        // without a code cannot use this endpoint to find out which emails have accounts.
        emailVerificationService.consumeVerification(email);

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new AuthException(EMAIL_IN_USE, HttpStatus.CONFLICT);
        }

        User user = User.builder()
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .phone(request.getPhone() == null || request.getPhone().isBlank() ? null : request.getPhone().strip())
                .role(role)
                .emailVerified(true)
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

    /**
     * Sign in with Google. The ID token is checked first (signature, expiry, issuer, audience and
     * verified email), so nothing below runs for a fake or foreign token.
     * <ul>
     *   <li>Existing ADMIN: 403. Existing PARENT or DRIVER: signed in (any role sent is ignored).</li>
     *   <li>No account and no role: nothing is created; the app is told to ask for the role.</li>
     *   <li>No account and PARENT or DRIVER: the account is created from the Google name and
     *       email, marked as verified, and signed in. ADMIN: 403, as in register.</li>
     * </ul>
     */
    @Transactional
    public GoogleSignInResult googleSignIn(GoogleSignInRequest request) {
        GoogleIdentity google = googleIdTokenChecker.check(request.getIdToken());
        Optional<User> found = userRepository.findByEmailIgnoreCase(google.email());

        if (found.isPresent()) {
            User user = found.get();
            if (user.getRole() == Role.ADMIN) {
                throw new AuthException(ADMIN_USE_WEB_SIGN_IN, HttpStatus.FORBIDDEN);
            }
            // Google has just proved this person owns the email.
            user.setEmailVerified(true);
            IssuedToken issued = jwtService.createToken(user);
            IssuedToken refresh = refreshTokenService.issue(user);
            log.info("Google sign-in for {} account with id {}.", user.getRole(), user.getId());
            return new GoogleSignInResult.SignedIn(LoginResponse.of(issued, refresh, user));
        }

        String fullName = nameForNewAccount(google);
        if (request.getRole() == null || request.getRole().isBlank()) {
            return new GoogleSignInResult.RoleRequired(GoogleRoleRequiredResponse.of(google.email(), fullName));
        }
        Role role = parseSelfServiceRole(request.getRole());
        if (google.email().length() > MAX_EMAIL_LENGTH) {
            throw new AuthException(EMAIL_TOO_LONG, HttpStatus.BAD_REQUEST);
        }

        User user = User.builder()
                .email(google.email())
                .password(unusablePasswordHash())
                .fullName(fullName)
                .role(role)
                .emailVerified(true)
                .build();
        User saved;
        try {
            saved = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            // The same Google account signed up twice at the same moment.
            throw new AuthException(EMAIL_IN_USE, HttpStatus.CONFLICT);
        }

        IssuedToken issued = jwtService.createToken(saved);
        IssuedToken refresh = refreshTokenService.issue(saved);
        log.info("Registered new {} account with id {} using Google sign-in.", saved.getRole(), saved.getId());
        return new GoogleSignInResult.Registered(LoginResponse.of(issued, refresh, saved));
    }

    /**
     * Exchanges a refresh token for a new access token and the next refresh token. The old refresh
     * token stops working here, so the app must save both new values together.
     *
     * <p>Refused with 401 "Please sign in again." when the token is unknown, expired or already
     * revoked. An account that has become an ADMIN since it signed in is refused as well and its
     * tokens are revoked: admins belong on the admin web page, never in the app.
     *
     * <p>noRollbackFor for the same reason as {@link RefreshTokenService#rotate}: the revoking
     * below, and the one that method does when it finds a token used twice, must survive the 401
     * or 403 that reports them. A rolled-back revoke would leave every token working.
     */
    @Transactional(noRollbackFor = AuthException.class)
    public TokenPair refresh(RefreshRequest request) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(request.getRefreshToken().trim());
        if (rotation.user().getRole() == Role.ADMIN) {
            refreshTokenService.revokeAllFor(rotation.user());
            throw new AuthException(ADMIN_USE_WEB_SIGN_IN, HttpStatus.FORBIDDEN);
        }
        IssuedToken issued = jwtService.createToken(rotation.user());
        return TokenPair.of(issued, rotation.refreshToken());
    }

    /**
     * Signs this one device out by revoking its refresh token. Other devices stay signed in.
     * An unknown or already-revoked token is accepted quietly, so logout always succeeds and
     * never reveals whether the token existed.
     *
     * <p>The access token already issued is not withdrawn: nothing is looked up when it is
     * checked, so it keeps working until it expires. See {@link JwtService}.
     */
    @Transactional
    public void logout(LogoutRequest request) {
        refreshTokenService.revoke(request.getRefreshToken().trim());
    }

    /**
     * Google accounts have no NovaSys password, but the password column cannot be empty.
     * This stores the BCrypt hash of 32 random bytes from SecureRandom and throws the random
     * value away at once: nobody (not even the server) knows a password that matches it, so
     * POST /api/auth/login always answers "Invalid email or password" for this account.
     */
    private String unusablePasswordHash() {
        byte[] secret = new byte[UNUSABLE_PASSWORD_BYTES];
        random.nextBytes(secret);
        return passwordEncoder.encode(Base64.getEncoder().encodeToString(secret));
    }

    /** Google's name (cut to the column size), or the part of the email before the @. */
    private static String nameForNewAccount(GoogleIdentity google) {
        String name = google.fullName().isBlank()
                ? google.email().substring(0, Math.max(google.email().indexOf('@'), 1))
                : google.fullName();
        return name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH).strip() : name;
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
