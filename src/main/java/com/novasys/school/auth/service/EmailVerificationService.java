package com.novasys.school.auth.service;

import com.novasys.school.auth.entity.CodePurpose;
import com.novasys.school.auth.entity.EmailVerificationCode;
import com.novasys.school.auth.exception.AuthException;
import com.novasys.school.auth.repository.EmailVerificationCodeRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * Sends and checks 6-digit emailed codes, for registration (this class) and for password reset
 * (PasswordResetService, which uses {@link #issueCode} and {@link #checkCode}).
 *
 * Rules, the same for both purposes but counted separately: a code has 5 tries. An email gets at
 * most 1 code per 60 seconds and 5 per hour. Only a BCrypt hash of each code is stored. A code
 * only works for its own purpose. Registration codes are valid for 10 minutes.
 */
@Service
@Slf4j
public class EmailVerificationService {

    static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    static final Duration RESEND_WAIT = Duration.ofSeconds(60);
    static final int MAX_CODES_PER_HOUR = 5;
    /** The period MAX_CODES_PER_HOUR is counted over. */
    static final Duration CODE_LIMIT_WINDOW = Duration.ofHours(1);
    static final int MAX_ATTEMPTS = 5;
    /** Codes are 000000 to 999999: a random number below this limit, padded to 6 digits. */
    static final int CODE_LIMIT = 1_000_000;
    static final String CODE_FORMAT = "%06d";

    static final String NO_CODE = "No code was sent to this email. Please request a new code.";
    static final String CODE_USED = "This code has already been used. Please request a new code.";
    static final String CODE_EXPIRED = "This code has expired. Please request a new code.";
    static final String TOO_MANY_ATTEMPTS = "Too many wrong attempts. Please request a new code.";
    static final String WRONG_CODE = "Wrong code. You have %d %s left.";

    /** How long after entering the right code the account can be created. */
    static final Duration VERIFIED_EMAIL_VALID_FOR = Duration.ofMinutes(30);
    static final String EMAIL_NOT_VERIFIED = "Please verify your email address first: request a code, "
            + "enter it, and then create your account within 30 minutes.";

    private final EmailVerificationCodeRepository codeRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificationCodeMailer mailer;
    private final SecureRandom random = new SecureRandom();

    public EmailVerificationService(EmailVerificationCodeRepository codeRepository,
                                    PasswordEncoder passwordEncoder,
                                    VerificationCodeMailer mailer) {
        this.codeRepository = codeRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailer = mailer;
    }

    /**
     * Sends a new registration code, unless the rate limit is reached. Either way the caller answers
     * "success", so the reply never tells anyone whether an email exists or was limited.
     */
    @Transactional
    public void sendCode(String rawEmail) {
        String email = normalize(rawEmail);
        String code = issueCode(email, CodePurpose.REGISTRATION, CODE_LIFETIME);
        if (code != null) {
            mailer.send(email, code, CODE_LIFETIME);
        }
    }

    /**
     * Checks the newest registration code for this email. A wrong guess is counted even though an
     * error is returned (noRollbackFor), so the 5-attempt limit cannot be avoided.
     */
    @Transactional(noRollbackFor = AuthException.class)
    public void verifyCode(String rawEmail, String code) {
        EmailVerificationCode saved = checkCode(normalize(rawEmail), CodePurpose.REGISTRATION, code);
        // Proof for POST /api/auth/register that this person owns the email.
        saved.setVerifiedAt(Instant.now());
    }

    /**
     * Used by registration: finds a verification of this email from the last 30 minutes that no
     * registration has used yet, and uses it up, so it cannot create a second account. Throws a
     * 403 if there is none. If the registration fails afterwards, its transaction is rolled back
     * and the verification can still be used.
     */
    @Transactional
    public void consumeVerification(String rawEmail) {
        String email = normalize(rawEmail);
        Instant now = Instant.now();
        EmailVerificationCode verification = codeRepository
                .findFirstByEmailAndPurposeAndVerifiedAtAfterAndConsumedAtIsNullOrderByVerifiedAtDesc(
                        email, CodePurpose.REGISTRATION, now.minus(VERIFIED_EMAIL_VALID_FOR))
                .orElseThrow(() -> new AuthException(EMAIL_NOT_VERIFIED, HttpStatus.FORBIDDEN));
        verification.setConsumedAt(now);
    }

    /**
     * Creates and stores (hashed) a new code for this email and purpose, and returns it so the
     * caller can email it. Returns null when the rate limit is reached. Older open codes for the
     * same email and purpose stop working. Must run inside the caller's transaction.
     */
    String issueCode(String email, CodePurpose purpose, Duration lifetime) {
        Instant now = Instant.now();
        if (codeRepository.countByEmailAndPurposeAndCreatedAtAfter(email, purpose, now.minus(RESEND_WAIT)) > 0
                || codeRepository.countByEmailAndPurposeAndCreatedAtAfter(
                        email, purpose, now.minus(CODE_LIMIT_WINDOW)) >= MAX_CODES_PER_HOUR) {
            log.info("{} code not sent to {}: rate limit reached", purpose, email);
            return null;
        }

        String code = CODE_FORMAT.formatted(random.nextInt(CODE_LIMIT));
        codeRepository.markAllUsed(email, purpose); // an older code stops working when a new one is sent
        codeRepository.save(EmailVerificationCode.builder()
                .email(email)
                .purpose(purpose)
                .codeHash(passwordEncoder.encode(code))
                .expiresAt(now.plus(lifetime))
                .attempts(0)
                .used(false)
                .createdAt(now)
                .build());
        return code;
    }

    /**
     * Checks a code against the newest code for this email and purpose and, when it is right,
     * marks it used and returns it. Otherwise throws a 400 (no code, used, expired, too many
     * attempts, or wrong - a wrong guess is counted). The caller's transaction must not roll back
     * on AuthException, or the wrong-guess count would be lost.
     */
    EmailVerificationCode checkCode(String email, CodePurpose purpose, String code) {
        EmailVerificationCode saved = codeRepository.findFirstByEmailAndPurposeOrderByCreatedAtDescIdDesc(email, purpose)
                .orElseThrow(() -> new AuthException(NO_CODE, HttpStatus.BAD_REQUEST));

        if (saved.isUsed()) {
            throw new AuthException(CODE_USED, HttpStatus.BAD_REQUEST);
        }
        if (!Instant.now().isBefore(saved.getExpiresAt())) {
            throw new AuthException(CODE_EXPIRED, HttpStatus.BAD_REQUEST);
        }
        if (saved.getAttempts() >= MAX_ATTEMPTS) {
            throw new AuthException(TOO_MANY_ATTEMPTS, HttpStatus.BAD_REQUEST);
        }
        if (!passwordEncoder.matches(code, saved.getCodeHash())) {
            saved.setAttempts(saved.getAttempts() + 1);
            int left = MAX_ATTEMPTS - saved.getAttempts();
            throw new AuthException(left == 0 ? TOO_MANY_ATTEMPTS
                    : WRONG_CODE.formatted(left, left == 1 ? "attempt" : "attempts"), HttpStatus.BAD_REQUEST);
        }
        saved.setUsed(true);
        return saved;
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
