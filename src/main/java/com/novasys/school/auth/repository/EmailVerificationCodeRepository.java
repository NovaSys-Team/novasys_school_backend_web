package com.novasys.school.auth.repository;

import com.novasys.school.auth.entity.EmailVerificationCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface EmailVerificationCodeRepository extends JpaRepository<EmailVerificationCode, Long> {

    /** How many codes were sent to this email since the given time (for the rate limit). */
    long countByEmailAndCreatedAtAfter(String email, Instant since);

    /**
     * The newest code for this email, locked until the transaction ends, so two requests at the
     * same moment cannot both use it or both skip counting a wrong attempt.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerificationCode> findFirstByEmailOrderByCreatedAtDescIdDesc(String email);

    /**
     * The newest verification of this email made after the given time and not yet used by a
     * registration, locked until the transaction ends so two registrations cannot both use it.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerificationCode> findFirstByEmailAndVerifiedAtAfterAndConsumedAtIsNullOrderByVerifiedAtDesc(
            String email, Instant since);

    /** Kills every still-open code for this email (called when a new code is sent). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update EmailVerificationCode c set c.used = true where c.email = :email and c.used = false")
    int markAllUsed(@Param("email") String email);
}
