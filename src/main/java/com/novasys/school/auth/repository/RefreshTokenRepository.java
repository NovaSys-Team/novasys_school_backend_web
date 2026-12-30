package com.novasys.school.auth.repository;

import com.novasys.school.auth.entity.RefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

/** Refresh tokens are always found by their hash: the token itself is the only key the app has. */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /**
     * The row for this token hash, locked until the transaction ends, so two refreshes with the
     * same token cannot both rotate it. Same reason as the lock in
     * {@link EmailVerificationCodeRepository}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Revokes every live token of this user. Used when the same token is seen from two parties,
     * which means one of them copied it.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update RefreshToken t set t.revokedAt = :now "
            + "where t.user.id = :userId and t.revokedAt is null")
    int revokeAllForUser(@Param("userId") Long userId, @Param("now") Instant now);

    /** Rows that expired before the given moment, cleared out by the nightly cleanup. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from RefreshToken t where t.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") Instant before);

    /** How many live tokens this user has: one per signed-in device. Used by the tests. */
    long countByUserIdAndRevokedAtIsNull(Long userId);
}
