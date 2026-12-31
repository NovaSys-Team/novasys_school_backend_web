package com.novasys.school.auth.service;

import com.novasys.school.auth.dto.IssuedToken;
import com.novasys.school.auth.entity.RefreshToken;
import com.novasys.school.auth.exception.AuthException;
import com.novasys.school.auth.repository.RefreshTokenRepository;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Issuing, rotating and revoking refresh tokens, and what happens when a token that has already
 * been rotated away is presented again.
 */
@SpringBootTest
@Transactional
class RefreshTokenServiceTests {

    private static final String PARENT_EMAIL = "test.refresh.parent@example.com";
    private static final String OTHER_EMAIL = "test.refresh.other@example.com";

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User parent;

    @BeforeEach
    void setUp() {
        parent = saveUser(PARENT_EMAIL);
    }

    // ---------- issuing ----------

    @Test
    void anIssuedTokenIsStoredOnlyAsAHashAndLastsThirtyDays() {
        Instant before = Instant.now();

        IssuedToken issued = refreshTokenService.issue(parent);

        assertThat(issued.token()).isNotBlank();
        assertThat(issued.expiresAt()).isCloseTo(before.plus(Duration.ofDays(30)), within(Duration.ofMinutes(1)));

        RefreshToken stored = onlyRowOf(parent);
        assertThat(stored.getTokenHash())
                .isNotEqualTo(issued.token())
                .hasSize(64)
                .matches("[0-9a-f]{64}");
        assertThat(stored.isLiveAt(Instant.now())).isTrue();
        assertThat(stored.getReplacedBy()).isNull();
    }

    @Test
    void eachSignInAddsItsOwnRowSoOneDeviceDoesNotAffectAnother() {
        refreshTokenService.issue(parent);
        refreshTokenService.issue(parent);

        assertThat(refreshTokenRepository.countByUserIdAndRevokedAtIsNull(parent.getId())).isEqualTo(2);
    }

    // ---------- rotation ----------

    @Test
    void refreshingReturnsANewTokenAndRevokesTheOldOne() {
        IssuedToken first = refreshTokenService.issue(parent);

        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(first.token());

        assertThat(rotation.user().getId()).isEqualTo(parent.getId());
        assertThat(rotation.refreshToken().token()).isNotEqualTo(first.token());
        assertThat(refreshTokenRepository.countByUserIdAndRevokedAtIsNull(parent.getId())).isEqualTo(1);
    }

    @Test
    void aTokenCanBeRotatedManyTimesInARow() {
        String token = refreshTokenService.issue(parent).token();

        for (int i = 0; i < 5; i++) {
            token = refreshTokenService.rotate(token).refreshToken().token();
        }

        assertThat(refreshTokenService.rotate(token)).isNotNull();
    }

    @Test
    void anUnknownTokenIsRefused() {
        assertThatThrownBy(() -> refreshTokenService.rotate("made-up-token-that-was-never-issued"))
                .isInstanceOf(AuthException.class)
                .hasMessage(RefreshTokenService.SIGN_IN_AGAIN)
                .extracting(error -> ((AuthException) error).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void anExpiredTokenIsRefused() {
        IssuedToken issued = refreshTokenService.issue(parent);
        RefreshToken row = onlyRowOf(parent);
        row.setExpiresAt(Instant.now().minus(Duration.ofMinutes(1)));
        refreshTokenRepository.saveAndFlush(row);

        assertThatThrownBy(() -> refreshTokenService.rotate(issued.token()))
                .isInstanceOf(AuthException.class)
                .hasMessage(RefreshTokenService.SIGN_IN_AGAIN);
    }

    // ---------- reuse of an already rotated token ----------

    @Test
    void reusingARotatedTokenInsideTheGraceWindowIsTreatedAsARetryAfterALostReply() {
        IssuedToken first = refreshTokenService.issue(parent);
        // The app rotated, but imagine the reply never arrived, so it still holds `first`.
        refreshTokenService.rotate(first.token());

        RefreshTokenService.Rotation retry = refreshTokenService.rotate(first.token());

        assertThat(retry.refreshToken().token()).isNotEqualTo(first.token());
        // The account is still signed in on this one device, with exactly one live token.
        assertThat(refreshTokenRepository.countByUserIdAndRevokedAtIsNull(parent.getId())).isEqualTo(1);
        // And the token handed back by the retry works.
        assertThat(refreshTokenService.rotate(retry.refreshToken().token())).isNotNull();
    }

    @Test
    void reusingARotatedTokenAfterTheGraceWindowEndsEverySessionForThatAccount() {
        IssuedToken first = refreshTokenService.issue(parent);
        IssuedToken secondDevice = refreshTokenService.issue(parent);
        refreshTokenService.rotate(first.token());
        backdateRevocationOf(first, Duration.ofMinutes(5));

        assertThatThrownBy(() -> refreshTokenService.rotate(first.token()))
                .isInstanceOf(AuthException.class)
                .hasMessage(RefreshTokenService.SIGN_IN_AGAIN);

        assertThat(refreshTokenRepository.countByUserIdAndRevokedAtIsNull(parent.getId())).isZero();
        assertThatThrownBy(() -> refreshTokenService.rotate(secondDevice.token()))
                .isInstanceOf(AuthException.class);
    }

    @Test
    void onlyOneRetryIsToleratedPerRotation() {
        IssuedToken first = refreshTokenService.issue(parent);
        refreshTokenService.rotate(first.token());
        refreshTokenService.rotate(first.token());

        // A second replay means the replacement has itself been used: no longer a lost reply.
        assertThatThrownBy(() -> refreshTokenService.rotate(first.token()))
                .isInstanceOf(AuthException.class)
                .hasMessage(RefreshTokenService.SIGN_IN_AGAIN);
        assertThat(refreshTokenRepository.countByUserIdAndRevokedAtIsNull(parent.getId())).isZero();
    }

    @Test
    void oneAccountsReuseDoesNotTouchAnotherAccount() {
        User other = saveUser(OTHER_EMAIL);
        IssuedToken otherToken = refreshTokenService.issue(other);
        IssuedToken first = refreshTokenService.issue(parent);
        refreshTokenService.rotate(first.token());
        backdateRevocationOf(first, Duration.ofMinutes(5));

        assertThatThrownBy(() -> refreshTokenService.rotate(first.token()))
                .isInstanceOf(AuthException.class);

        assertThat(refreshTokenRepository.countByUserIdAndRevokedAtIsNull(other.getId())).isEqualTo(1);
        assertThat(refreshTokenService.rotate(otherToken.token())).isNotNull();
    }

    // ---------- logout ----------

    @Test
    void revokingATokenStopsItRefreshingButLeavesOtherDevicesAlone() {
        IssuedToken phone = refreshTokenService.issue(parent);
        IssuedToken tablet = refreshTokenService.issue(parent);

        refreshTokenService.revoke(phone.token());

        assertThatThrownBy(() -> refreshTokenService.rotate(phone.token()))
                .isInstanceOf(AuthException.class)
                .hasMessage(RefreshTokenService.SIGN_IN_AGAIN);
        assertThat(refreshTokenService.rotate(tablet.token())).isNotNull();
    }

    @Test
    void revokingAnUnknownOrAlreadyRevokedTokenIsAcceptedQuietly() {
        IssuedToken issued = refreshTokenService.issue(parent);
        refreshTokenService.revoke(issued.token());

        // Neither of these may throw: signing out must always be able to finish.
        refreshTokenService.revoke(issued.token());
        refreshTokenService.revoke("made-up-token-that-was-never-issued");
    }

    @Test
    void revokingEveryTokenSignsOutEveryDevice() {
        IssuedToken phone = refreshTokenService.issue(parent);
        IssuedToken tablet = refreshTokenService.issue(parent);

        assertThat(refreshTokenService.revokeAllFor(parent)).isEqualTo(2);

        assertThatThrownBy(() -> refreshTokenService.rotate(phone.token())).isInstanceOf(AuthException.class);
        assertThatThrownBy(() -> refreshTokenService.rotate(tablet.token())).isInstanceOf(AuthException.class);
    }

    // ---------- cleanup ----------

    @Test
    void theCleanupDeletesExpiredRowsAndKeepsLiveOnes() {
        IssuedToken live = refreshTokenService.issue(parent);
        RefreshToken old = refreshTokenRepository.save(RefreshToken.builder()
                .user(parent)
                .tokenHash("0".repeat(64))
                .expiresAt(Instant.now().minus(Duration.ofDays(60)))
                .createdAt(Instant.now().minus(Duration.ofDays(90)))
                .build());

        int deleted = refreshTokenService.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(30)));

        assertThat(deleted).isEqualTo(1);
        assertThat(refreshTokenRepository.findById(old.getId())).isEmpty();
        assertThat(refreshTokenService.rotate(live.token())).isNotNull();
    }

    // ---------- helpers ----------

    private User saveUser(String email) {
        return userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode("made-up-pass-1"))
                .fullName("Test Parent")
                .role(Role.PARENT)
                .emailVerified(true)
                .build());
    }

    /** The single refresh token row of this user. Fails when there is not exactly one. */
    private RefreshToken onlyRowOf(User user) {
        return refreshTokenRepository.findAll().stream()
                .filter(row -> row.getUser().getId().equals(user.getId()))
                .reduce((a, b) -> {
                    throw new IllegalStateException("Expected exactly one refresh token row.");
                })
                .orElseThrow(() -> new IllegalStateException("Expected one refresh token row, found none."));
    }

    /**
     * Pretends the rotation of this token happened longer ago, so the reuse grace window has
     * passed. Cheaper and steadier than making the test wait.
     */
    private void backdateRevocationOf(IssuedToken token, Duration ago) {
        RefreshToken row = rowOf(token);
        row.setRevokedAt(Instant.now().minus(ago));
        refreshTokenRepository.saveAndFlush(row);
    }

    /** The row for exactly this token, found the same way the service finds it. */
    private RefreshToken rowOf(IssuedToken token) {
        return refreshTokenRepository.findByTokenHash(sha256Hex(token.token()))
                .orElseThrow(() -> new IllegalStateException("No row for that token."));
    }

    /** Repeated here on purpose: the test should fail if the service changes how it hashes. */
    private static String sha256Hex(String rawToken) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
