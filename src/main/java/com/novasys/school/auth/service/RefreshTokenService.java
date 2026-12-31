package com.novasys.school.auth.service;

import com.novasys.school.auth.dto.IssuedToken;
import com.novasys.school.auth.entity.RefreshToken;
import com.novasys.school.auth.exception.AuthException;
import com.novasys.school.auth.repository.RefreshTokenRepository;
import com.novasys.school.entity.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Issues, rotates and revokes the refresh tokens that keep a parent signed in between app starts.
 *
 * <p>The access token is checked by its signature alone and cannot be withdrawn, so the refresh
 * token is the part that logout can actually revoke. Signing out revokes one device's row; the
 * access token already issued keeps working until it expires on its own.
 *
 * <p><b>Rotation.</b> Every refresh returns a new refresh token and revokes the one just used.
 * A copy taken off a device therefore works only until the real device refreshes once. After
 * that, using the copy presents an already-revoked token, and that is the signal that two parties
 * hold the same token: every refresh token for the account is revoked and everyone signs in again.
 *
 * <p><b>The grace window.</b> A revoked token is not always theft. If the reply to a refresh never
 * reached the app (the request was cut off, or the app was killed mid-refresh), the app still holds
 * the old token and will retry with it, through no fault of its own. So a reuse within
 * {@code novasys.jwt.refresh-reuse-grace} of the revocation, whose replacement has not itself been
 * used yet, is treated as that retry: the unused replacement is revoked and a fresh pair is issued.
 * Exactly one such retry is tolerated per rotation; a second one, or any reuse after the window,
 * revokes the account's tokens. The cost of this leeway is that a stolen token used inside the
 * window is accepted. That is deliberate: the alternative signs real parents out over a lost reply,
 * which would happen far more often than theft. Keep the window short.
 */
@Slf4j
@Service
public class RefreshTokenService {

    /** Sent for every refresh that is refused, whatever the reason: nothing is revealed. */
    static final String SIGN_IN_AGAIN = "Please sign in again.";

    /** 32 bytes of randomness, so the token cannot be guessed and needs no slow hash. */
    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository repository;
    private final Duration lifetime;
    private final Duration reuseGrace;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository,
                              @Value("${novasys.jwt.refresh-token-lifetime:30d}") Duration lifetime,
                              @Value("${novasys.jwt.refresh-reuse-grace:60s}") Duration reuseGrace) {
        this.repository = repository;
        this.lifetime = lifetime;
        this.reuseGrace = reuseGrace;
    }

    /** A new refresh token for a device that has just signed in. */
    @Transactional
    public IssuedToken issue(User user) {
        return mint(user, Instant.now()).issued();
    }

    /**
     * Exchanges a refresh token for the next one in the chain. Throws 401 with
     * {@link #SIGN_IN_AGAIN} when the token is unknown, expired, or revoked outside the grace
     * window; in that last case every refresh token for the account is revoked first.
     *
     * <p>noRollbackFor is what makes that revoking stick. Spring rolls a transaction back when a
     * RuntimeException leaves it, so without this the revoking would be undone by the very 401
     * that reports it, and the warning in the log would be the only trace: the tokens would all
     * still work. Nothing else here writes before throwing, so keeping the transaction is safe.
     * Anything added later that writes on a failing path must check this still holds.
     */
    @Transactional(noRollbackFor = AuthException.class)
    public Rotation rotate(String rawToken) {
        Instant now = Instant.now();
        RefreshToken current = currentForRotation(hash(rawToken), now);
        User user = current.getUser();

        Minted next = mint(user, now);
        current.setRevokedAt(now);
        current.setReplacedBy(next.row());

        log.info("Rotated the refresh token of {} account with id {}.", user.getRole(), user.getId());
        return new Rotation(user, next.issued());
    }

    /**
     * Signs one device out. Unknown and already-revoked tokens are ignored, so logout always
     * succeeds and never tells the caller whether the token existed.
     */
    @Transactional
    public void revoke(String rawToken) {
        Instant now = Instant.now();
        repository.findByTokenHash(hash(rawToken)).ifPresent(row -> {
            if (row.isRevoked()) {
                return;
            }
            row.setRevokedAt(now);
            log.info("Signed out one device of {} account with id {}.",
                    row.getUser().getRole(), row.getUser().getId());
        });
    }

    /**
     * Revokes every live refresh token of this account, so all of its devices must sign in again.
     * Used when an account turns out to be an ADMIN, which does not belong in the app.
     */
    @Transactional
    public int revokeAllFor(User user) {
        return repository.revokeAllForUser(user.getId(), Instant.now());
    }

    /** Deletes rows that expired before the given moment. Used by the nightly cleanup. */
    @Transactional
    public int deleteExpiredBefore(Instant before) {
        return repository.deleteExpiredBefore(before);
    }

    /**
     * The row to rotate from, or a thrown 401. A live token returns itself; a revoked one is
     * either a signed-out device, the lost-reply retry described on this class, or proof that the
     * token is in two places, which ends every session for the account.
     */
    private RefreshToken currentForRotation(String tokenHash, Instant now) {
        RefreshToken row = repository.findByTokenHash(tokenHash).orElseThrow(RefreshTokenService::signInAgain);

        if (!row.isRevoked()) {
            if (row.isExpiredAt(now)) {
                throw signInAgain();
            }
            return row;
        }

        // Read the id before any bulk update: revokeAllForUser clears the persistence context.
        Long userId = row.getUser().getId();
        RefreshToken replacement = row.getReplacedBy();

        if (replacement == null) {
            // Revoked by signing out, not by rotation, so it points nowhere: this device is simply
            // no longer signed in. An app retrying with it is not evidence of theft, so the other
            // devices of this account are left alone.
            throw signInAgain();
        }

        if (row.getRevokedAt().isAfter(now.minus(reuseGrace)) && replacement.isLiveAt(now)) {
            log.info("A refresh token of user id {} was reused within the {}-second grace window and its "
                            + "replacement was still unused: treating it as a retry after a lost reply.",
                    userId, reuseGrace.toSeconds());
            return replacement;
        }

        int revoked = repository.revokeAllForUser(userId, now);
        log.warn("A revoked refresh token was presented for user id {}: the same token is held by more than "
                + "one party. Revoked {} live token(s); every device for that account must sign in again.",
                userId, revoked);
        throw signInAgain();
    }

    /** Creates and stores one new refresh token row, returning both the row and the raw token. */
    private Minted mint(User user, Instant now) {
        byte[] secret = new byte[TOKEN_BYTES];
        random.nextBytes(secret);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        Instant expiresAt = now.plus(lifetime);

        RefreshToken row = repository.save(RefreshToken.builder()
                .user(user)
                .tokenHash(hash(rawToken))
                .expiresAt(expiresAt)
                .createdAt(now)
                .build());

        return new Minted(row, new IssuedToken(rawToken, expiresAt));
    }

    /** Lowercase hex SHA-256. Fast on purpose: see the note on this class. */
    private static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            // Every Java platform is required to provide SHA-256.
            throw new IllegalStateException("SHA-256 is not available on this Java platform.", ex);
        }
    }

    private static AuthException signInAgain() {
        return new AuthException(SIGN_IN_AGAIN, HttpStatus.UNAUTHORIZED);
    }

    /** The account the rotated token belongs to, and the refresh token that replaces it. */
    public record Rotation(User user, IssuedToken refreshToken) {
    }

    /** A stored row together with the raw token, which exists only in this reply. */
    private record Minted(RefreshToken row, IssuedToken issued) {
    }
}
