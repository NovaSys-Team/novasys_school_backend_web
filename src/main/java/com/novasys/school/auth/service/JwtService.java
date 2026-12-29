package com.novasys.school.auth.service;

import com.novasys.school.auth.dto.IssuedToken;
import com.novasys.school.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * Creates and checks the HS256-signed JWTs that the mobile app sends after login.
 *
 * <p>The signing secret comes from the novasys.jwt.secret setting (environment variable
 * NOVASYS_JWT_SECRET) and must be at least 32 bytes. When it is not set, a random secret is
 * generated at startup, so every token stops working when the application restarts.
 * The secret is never logged.
 *
 * <p>How long a token lasts comes from novasys.jwt.access-token-lifetime (default 24 hours).
 * This token is checked by its signature alone: nothing is looked up, so it cannot be withdrawn
 * before it expires. Signing out revokes the refresh token instead
 * (see {@link RefreshTokenService}), which means a token already issued keeps working for the
 * rest of its lifetime. Shortening the lifetime shortens that window, at the cost of a refresh
 * call for every parent that often.
 */
@Slf4j
@Service
public class JwtService {

    /** Used when novasys.jwt.access-token-lifetime is not set. */
    public static final Duration DEFAULT_TOKEN_LIFETIME = Duration.ofHours(24);
    public static final String CLAIM_EMAIL = "email";
    public static final String CLAIM_ROLE = "role";

    static final int MIN_SECRET_BYTES = 32;

    private final SecretKey signingKey;
    private final JwtParser parser;
    private final Duration tokenLifetime;

    public JwtService(@Value("${novasys.jwt.secret:}") String secret,
                      @Value("${novasys.jwt.access-token-lifetime:24h}") Duration tokenLifetime) {
        this.tokenLifetime = tokenLifetime;
        if (secret == null || secret.isBlank()) {
            this.signingKey = Jwts.SIG.HS256.key().build();
            log.warn("NOVASYS_JWT_SECRET is not set: using a random JWT secret for this run only. "
                    + "Every login token will stop working when the application restarts. "
                    + "Set NOVASYS_JWT_SECRET (at least {} characters) to keep tokens valid across restarts.",
                    MIN_SECRET_BYTES);
        } else {
            byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
            if (secretBytes.length < MIN_SECRET_BYTES) {
                throw new IllegalStateException("NOVASYS_JWT_SECRET must be at least " + MIN_SECRET_BYTES
                        + " bytes long for HS256.");
            }
            this.signingKey = Keys.hmacShaKeyFor(secretBytes);
        }
        this.parser = Jwts.parser().verifyWith(signingKey).build();
    }


    /** How long a freshly signed token lasts. */
    public Duration tokenLifetime() {
        return tokenLifetime;
    }

    /** Signs a token for this user: subject = user id, plus email and role claims. */
    public IssuedToken createToken(User user) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(tokenLifetime);
        String token = Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim(CLAIM_EMAIL, user.getEmail())
                .claim(CLAIM_ROLE, user.getRole().name())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /**
     * Checks the signature and expiry date. Returns the claims (subject = user id, email, role)
     * when the token is valid, or empty when it is missing, malformed, tampered with or expired.
     */
    public Optional<Claims> validateToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(parser.parseSignedClaims(token).getPayload());
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Rejected JWT: {}", ex.getMessage());
            return Optional.empty();
        }
    }
}
