package com.novasys.school.auth.repository;

import com.novasys.school.auth.entity.CodePurpose;
import com.novasys.school.auth.entity.EmailVerificationCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

/** Every query is for one {@link CodePurpose}, so registration and password reset codes never mix. */
public interface EmailVerificationCodeRepository extends JpaRepository<EmailVerificationCode, Long> {

    /** How many codes for this purpose were sent to this email since the given time (for the rate limit). */
    long countByEmailAndPurposeAndCreatedAtAfter(String email, CodePurpose purpose, Instant since);

    /**
     * The newest code for this email and purpose, locked until the transaction ends, so two
     * requests at the same moment cannot both use it or both skip counting a wrong attempt.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerificationCode> findFirstByEmailAndPurposeOrderByCreatedAtDescIdDesc(
            String email, CodePurpose purpose);

    /**
     * The newest verification of this email (for this purpose) made after the given time and not
     * yet used by a registration, locked until the transaction ends so two registrations cannot
     * both use it.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerificationCode>
            findFirstByEmailAndPurposeAndVerifiedAtAfterAndConsumedAtIsNullOrderByVerifiedAtDesc(
                    String email, CodePurpose purpose, Instant since);

    /** Kills every still-open code for this email and purpose (called when a new one is sent). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update EmailVerificationCode c set c.used = true "
            + "where c.email = :email and c.purpose = :purpose and c.used = false")
    int markAllUsed(@Param("email") String email, @Param("purpose") CodePurpose purpose);
}
