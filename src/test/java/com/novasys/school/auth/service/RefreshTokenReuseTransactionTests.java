package com.novasys.school.auth.service;

import com.novasys.school.auth.dto.IssuedToken;
import com.novasys.school.auth.entity.RefreshToken;
import com.novasys.school.auth.exception.AuthException;
import com.novasys.school.auth.repository.RefreshTokenRepository;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * That finding the same refresh token in two places really does end every session for the
 * account - after the transaction has committed.
 *
 * <p>These tests deliberately run with no test transaction, like
 * {@code ParentPaymentSummaryTransactionTests}. The revoking happens on a path that then throws
 * 401, and Spring rolls a transaction back when a RuntimeException leaves it. Inside a
 * {@code @Transactional} test that rollback never happens, so the revoking looks like it worked
 * when in a running server it would be undone - which is exactly the bug this file exists to
 * catch. Each test cleans up its own rows afterwards.
 */
// NON_KEYWORDS=YEAR is repeated here because this class overrides the datasource url, so the
// setting in src/test/resources/application.properties does not apply.
@SpringBootTest(properties =
        "spring.datasource.url=jdbc:h2:mem:refreshReuseCommitTests;DB_CLOSE_DELAY=-1;NON_KEYWORDS=YEAR")
class RefreshTokenReuseTransactionTests {

    private static final String EMAIL = "test.reuse.commit@example.com";

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private UserRepository userRepository;

    private User parent;

    @BeforeEach
    void setUp() {
        parent = userRepository.saveAndFlush(User.builder()
                .email(EMAIL)
                .password("not-a-real-hash")
                .fullName("Test Parent")
                .role(Role.PARENT)
                .emailVerified(true)
                .build());
    }

    @AfterEach
    void tearDown() {
        refreshTokenRepository.deleteAll(
                refreshTokenRepository.findAll().stream()
                        .filter(row -> row.getUser().getId().equals(parent.getId()))
                        .toList());
        userRepository.deleteById(parent.getId());
    }

    @Test
    void aTokenUsedTwiceRevokesEverySessionAndTheRevokingIsCommitted() {
        IssuedToken phone = refreshTokenService.issue(parent);
        IssuedToken tablet = refreshTokenService.issue(parent);
        // The phone refreshes normally, so its first token is now rotated away.
        IssuedToken rotated = refreshTokenService.rotate(phone.token()).refreshToken();
        // Put the rotation far enough in the past that a replay is no longer a lost reply.
        backdateRevocationOf(phone, Duration.ofMinutes(5));

        assertThatThrownBy(() -> refreshTokenService.rotate(phone.token()))
                .isInstanceOf(AuthException.class)
                .hasMessage(RefreshTokenService.SIGN_IN_AGAIN);

        // The whole point: this is read in a new transaction, after the failing one ended.
        assertThat(refreshTokenRepository.countByUserIdAndRevokedAtIsNull(parent.getId()))
                .as("every live token of the account must really be revoked, not rolled back")
                .isZero();
        assertThatThrownBy(() -> refreshTokenService.rotate(tablet.token()))
                .as("the other device must be signed out too")
                .isInstanceOf(AuthException.class);
        assertThatThrownBy(() -> refreshTokenService.rotate(rotated.token()))
                .as("and so must the token the phone is actually holding")
                .isInstanceOf(AuthException.class);
    }

    @Test
    void signingOutIsStillCommittedOnItsOwn() {
        IssuedToken phone = refreshTokenService.issue(parent);

        refreshTokenService.revoke(phone.token());

        assertThat(refreshTokenRepository.countByUserIdAndRevokedAtIsNull(parent.getId())).isZero();
        assertThatThrownBy(() -> refreshTokenService.rotate(phone.token()))
                .isInstanceOf(AuthException.class);
    }

    @Test
    void aNormalRotationIsCommittedToo() {
        IssuedToken first = refreshTokenService.issue(parent);

        IssuedToken second = refreshTokenService.rotate(first.token()).refreshToken();

        assertThat(refreshTokenRepository.countByUserIdAndRevokedAtIsNull(parent.getId())).isEqualTo(1);
        assertThat(refreshTokenService.rotate(second.token())).isNotNull();
    }

    private void backdateRevocationOf(IssuedToken token, Duration ago) {
        RefreshToken row = refreshTokenRepository.findAll().stream()
                .filter(candidate -> candidate.getUser().getId().equals(parent.getId())
                        && candidate.isRevoked() && candidate.getReplacedBy() != null)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No rotated row to backdate."));
        row.setRevokedAt(Instant.now().minus(ago));
        refreshTokenRepository.saveAndFlush(row);
    }
}
