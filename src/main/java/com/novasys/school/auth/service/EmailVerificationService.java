package com.novasys.school.auth.service;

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
 * Sends and checks 6-digit email verification codes.
 *
 * Rules: a code is valid for 10 minutes and has 5 tries. An email gets at most 1 code per
 * 60 seconds and 5 per hour. Only a BCrypt hash of each code is stored.
 */
@Service
@Slf4j
public class EmailVerificationService {

    static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    static final Duration RESEND_WAIT = Duration.ofSeconds(60);
    static final int MAX_CODES_PER_HOUR = 5;
    static final int MAX_ATTEMPTS = 5;

    static final String NO_CODE = "No code was sent to this email. Please request a new code.";
    static final String CODE_USED = "This code has already been used. Please request a new code.";
    static final String CODE_EXPIRED = "This code has expired. Please request a new code.";
    static final String TOO_MANY_ATTEMPTS = "Too many wrong attempts. Please request a new code.";
    static final String WRONG_CODE = "Wrong code. You have %d %s left.";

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
     * Sends a new code, unless the rate limit is reached. Either way the caller answers "success",
     * so the reply never tells anyone whether an email exists or was limited.
     */
    @Transactional
    public void sendCode(String rawEmail) {
        String email = normalize(rawEmail);
        Instant now = Instant.now();

        if (codeRepository.countByEmailAndCreatedAtAfter(email, now.minus(RESEND_WAIT)) > 0
                || codeRepository.countByEmailAndCreatedAtAfter(email, now.minus(Duration.ofHours(1)))
                        >= MAX_CODES_PER_HOUR) {
            log.info("Verification code not sent to {}: rate limit reached", email);
            return;
        }

        String code = "%06d".formatted(random.nextInt(1_000_000));
        codeRepository.markAllUsed(email); // an older code stops working when a new one is sent
        codeRepository.save(EmailVerificationCode.builder()
                .email(email)
                .codeHash(passwordEncoder.encode(code))
                .expiresAt(now.plus(CODE_LIFETIME))
                .attempts(0)
                .used(false)
                .createdAt(now)
                .build());
        mailer.send(email, code, CODE_LIFETIME);
    }

    /**
     * Checks the newest code for this email. A wrong guess is counted even though an error is
     * returned (noRollbackFor), so the 5-attempt limit cannot be avoided.
     */
    @Transactional(noRollbackFor = AuthException.class)
    public void verifyCode(String rawEmail, String code) {
        String email = normalize(rawEmail);
        EmailVerificationCode saved = codeRepository.findFirstByEmailOrderByCreatedAtDescIdDesc(email)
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
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
