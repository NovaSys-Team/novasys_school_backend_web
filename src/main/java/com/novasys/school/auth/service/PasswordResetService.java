package com.novasys.school.auth.service;

import com.novasys.school.auth.entity.CodePurpose;
import com.novasys.school.auth.exception.AuthException;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * Forgot password: POST /api/auth/forgot-password emails a 6-digit reset code, and
 * POST /api/auth/reset-password sets a new password with it. Uses the same code rules as
 * registration (EmailVerificationService): stored only as a hash, 5 tries, at most 1 code per
 * 60 seconds and 5 per hour per email. Reset codes are valid for 15 minutes and work only here.
 *
 * <p>Nothing here may reveal whether an email has an account. For an unknown email (or an admin
 * account) a code is still created and stored, with the same work and the same rate limits, but
 * it is never sent. So forgot-password always gives the same reply in about the same time, and a
 * wrong code later gets the same "Wrong code" answer as for a real account.
 */
@Service
@Slf4j
public class PasswordResetService {

    static final Duration RESET_CODE_LIFETIME = Duration.ofMinutes(15);

    private final EmailVerificationService codes;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificationCodeMailer mailer;
    /**
     * The email is sent in the background: sending takes a second or more, and doing it during
     * the request would make real accounts answer slower than unknown emails.
     */
    private final TaskExecutor mailExecutor;

    public PasswordResetService(EmailVerificationService codes, UserRepository userRepository,
                                PasswordEncoder passwordEncoder, VerificationCodeMailer mailer) {
        this.codes = codes;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailer = mailer;
        SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("password-reset-mail-");
        executor.setVirtualThreads(true);
        this.mailExecutor = executor;
    }

    /** Emails a reset code if the email belongs to a parent or driver. The caller always answers the same. */
    @Transactional
    public void sendResetCode(String rawEmail) {
        String email = EmailVerificationService.normalize(rawEmail);
        boolean canReset = resettableUser(email).isPresent();

        String code = codes.issueCode(email, CodePurpose.PASSWORD_RESET, RESET_CODE_LIFETIME);
        if (code == null || !canReset) {
            return; // rate limited, or no parent/driver account: nothing is sent
        }
        mailExecutor.execute(() -> mailer.sendPasswordReset(email, code, RESET_CODE_LIFETIME));
    }

    /**
     * Sets a new password when the reset code is right. The password rules are the same as for
     * registration and are checked first, so a too-short password does not use up an attempt.
     * A wrong guess is counted even though an error is returned (noRollbackFor).
     */
    @Transactional(noRollbackFor = AuthException.class)
    public void resetPassword(String rawEmail, String code, String newPassword) {
        // BCrypt accepts at most 72 bytes; letters such as é take 2 or more bytes each.
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > AuthService.MAX_PASSWORD_BYTES) {
            throw new AuthException(AuthService.PASSWORD_TOO_LONG, HttpStatus.BAD_REQUEST);
        }
        String email = EmailVerificationService.normalize(rawEmail);
        codes.checkCode(email, CodePurpose.PASSWORD_RESET, code); // throws unless right; marks it used

        // Only reachable without an account if someone guessed a code that was never sent
        // (about 5 in a million). Answer like a dead code.
        User user = resettableUser(email)
                .orElseThrow(() -> new AuthException(EmailVerificationService.CODE_EXPIRED, HttpStatus.BAD_REQUEST));

        user.setPassword(passwordEncoder.encode(newPassword));
        // The code proved that this person can read this email.
        user.setEmailVerified(true);
        log.info("Password reset for {} account with id {}.", user.getRole(), user.getId());
    }

    /** Parents and drivers only: admins manage their password outside the app. */
    private Optional<User> resettableUser(String email) {
        return userRepository.findByEmailIgnoreCase(email).filter(user -> user.getRole() != Role.ADMIN);
    }
}
