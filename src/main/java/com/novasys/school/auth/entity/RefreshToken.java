package com.novasys.school.auth.entity;

import com.novasys.school.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * One signed-in device. The app keeps the refresh token and sends it to POST /api/auth/refresh to
 * get a new access token, and to POST /api/auth/logout to sign out.
 *
 * <p>Only a SHA-256 hash of the token is stored, never the token itself. The token is 32 random
 * bytes, so there is nothing to guess and no dictionary to attack; a fast hash is right here,
 * unlike the emailed codes in {@link EmailVerificationCode}, which are short enough to need BCrypt.
 * A fast hash is also the only option, because the token is its own lookup key: BCrypt produces a
 * different hash every time and so cannot be looked up.
 *
 * <p>A row is dead when it is revoked (logout, or rotation replaced it) or past {@link #expiresAt}.
 * Rows are never updated in place on rotation: the old row is revoked and {@link #replacedBy}
 * points at the new one, so a reused token can still be recognised afterwards.
 */
@Entity
@Table(name = "refresh_tokens",
        indexes = {
                @Index(name = "idx_refresh_tokens_token_hash", columnList = "token_hash", unique = true),
                @Index(name = "idx_refresh_tokens_user_id", columnList = "user_id")
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The account this device is signed in to. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** Lowercase hex SHA-256 of the token: always 64 characters. */
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** When this token stopped working: logout, rotation, or a family-wide revoke. Null while live. */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    /**
     * The row that took this one's place when it was used to refresh. Null for a live token and
     * for one revoked by logout. Together with {@link #revokedAt} this tells a lost-response retry
     * (the app never received the replacement) apart from a token used by two different parties.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replaced_by_id")
    private RefreshToken replacedBy;

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /** Live means not revoked and not yet expired: the only state that may be used to refresh. */
    public boolean isLiveAt(Instant now) {
        return !isRevoked() && !isExpiredAt(now);
    }
}
