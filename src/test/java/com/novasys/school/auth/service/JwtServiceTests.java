package com.novasys.school.auth.service;

import com.novasys.school.auth.dto.IssuedToken;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class JwtServiceTests {

    /** A made-up value used only by these tests. */
    private static final String TEST_SECRET = "made-up-test-secret-0123456789-abcdefghij";

    private final JwtService jwtService = new JwtService(TEST_SECRET);

    @Test
    void aCreatedTokenValidatesAndHoldsTheUsersIdEmailAndRole() {
        Instant before = Instant.now();
        IssuedToken issued = jwtService.createToken(parent(7L));

        Claims claims = jwtService.validateToken(issued.token()).orElseThrow();
        assertThat(claims.getSubject()).isEqualTo("7");
        assertThat(claims.get(JwtService.CLAIM_EMAIL, String.class)).isEqualTo("test.parent@example.com");
        assertThat(claims.get(JwtService.CLAIM_ROLE, String.class)).isEqualTo("PARENT");
        assertThat(issued.expiresAt()).isCloseTo(before.plus(Duration.ofHours(24)), within(Duration.ofMinutes(1)));
        assertThat(claims.getExpiration().toInstant()).isCloseTo(issued.expiresAt(), within(Duration.ofSeconds(1)));
    }

    @Test
    void aTamperedTokenIsRejected() {
        String token = jwtService.createToken(driver(9L)).token();
        String[] parts = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        String forgedPayload = payload.replace("\"role\":\"DRIVER\"", "\"role\":\"PARENT\"");
        assertThat(forgedPayload).isNotEqualTo(payload);

        String tampered = parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(forgedPayload.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];

        assertThat(jwtService.validateToken(tampered)).isEmpty();
    }

    @Test
    void aTokenSignedWithAnotherSecretIsRejected() {
        JwtService otherServer = new JwtService("another-made-up-test-secret-9876543210-xyz");
        String token = otherServer.createToken(parent(7L)).token();

        assertThat(jwtService.validateToken(token)).isEmpty();
    }

    @Test
    void nonsenseOrMissingTokensAreRejectedWithoutAnError() {
        assertThat(jwtService.validateToken("this.is-not.a-real-token")).isEmpty();
        assertThat(jwtService.validateToken("")).isEmpty();
        assertThat(jwtService.validateToken(null)).isEmpty();
    }

    @Test
    void aSecretShorterThan32BytesIsRefused() {
        assertThatThrownBy(() -> new JwtService("too-short-secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void withoutASecretARandomOneIsUsed() {
        JwtService first = new JwtService("");
        JwtService second = new JwtService("");
        String token = first.createToken(parent(7L)).token();

        assertThat(first.validateToken(token)).isPresent();
        assertThat(second.validateToken(token)).isEmpty();
    }

    private static User parent(Long id) {
        return user(id, "test.parent@example.com", Role.PARENT);
    }

    private static User driver(Long id) {
        return user(id, "test.driver@example.com", Role.DRIVER);
    }

    private static User user(Long id, String email, Role role) {
        return User.builder().id(id).email(email).fullName("Test " + role).role(role).build();
    }
}
