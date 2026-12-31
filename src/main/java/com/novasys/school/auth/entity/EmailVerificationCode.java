package com.novasys.school.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

/**
 * One 6-digit emailed code, for registration or for a password reset (see {@link CodePurpose}).
 * Only a hash of the code is stored, never the code itself.
 * A code is dead when it is used, expired, has had too many wrong attempts, or a newer code was sent.
 */
@Entity
@Table(name = "email_verification_codes",
        indexes = @Index(name = "idx_email_verification_codes_email", columnList = "email"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailVerificationCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Always lowercase. */
    @Column(nullable = false, length = 160)
    private String email;

    @Column(name = "code_hash", nullable = false, length = 255)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Wrong guesses so far. */
    @Column(nullable = false)
    private int attempts;

    @Column(nullable = false)
    private boolean used;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** What this code is for. Existing rows (from before password reset existed) are REGISTRATION. */
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @ColumnDefault("'REGISTRATION'")
    @Column(nullable = false, length = 32)
    private CodePurpose purpose = CodePurpose.REGISTRATION;

    /**
     * When this code was entered correctly (POST /api/auth/verify-code). Null until then.
     * Registration needs one from the last 30 minutes.
     */
    @Column(name = "verified_at")
    private Instant verifiedAt;

    /** When a registration used this verification. Each verification allows one registration only. */
    @Column(name = "consumed_at")
    private Instant consumedAt;
}
