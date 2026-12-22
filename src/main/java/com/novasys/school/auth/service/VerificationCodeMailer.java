package com.novasys.school.auth.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Emails a verification code. The SMTP account comes from the environment variables
 * NOVASYS_MAIL_USERNAME and NOVASYS_MAIL_PASSWORD (see application.properties); they are never logged.
 *
 * When they are not set, the code is written to the log instead, so development still works
 * without an email account. That must never be used in production.
 */
@Component
@Slf4j
public class VerificationCodeMailer {

    static final String SUBJECT = "Your NovaSys verification code";

    private final JavaMailSender mailSender;
    private final String from;

    public VerificationCodeMailer(ObjectProvider<JavaMailSender> mailSender,
                                  @Value("${spring.mail.username:}") String username,
                                  @Value("${spring.mail.password:}") String password) {
        boolean configured = !username.isBlank() && !password.isBlank();
        this.mailSender = configured ? mailSender.getIfAvailable() : null;
        this.from = username.strip();
        if (this.mailSender == null) {
            log.warn("Email is NOT configured: NOVASYS_MAIL_USERNAME and NOVASYS_MAIL_PASSWORD are not set. "
                    + "Verification codes will be written to this log instead of being emailed. "
                    + "Use this for development only.");
        }
    }

    public void send(String email, String code, Duration validFor) {
        if (mailSender == null) {
            log.warn("[DEV ONLY - email not configured] Verification code for {}: {} (valid {} minutes)",
                    email, code, validFor.toMinutes());
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject(SUBJECT);
        message.setText("""
                Hello,

                Your NovaSys verification code is: %s

                It is valid for %d minutes. If you did not ask for this code, you can ignore this email.

                NovaSys School Transport
                """.formatted(code, validFor.toMinutes()));
        try {
            mailSender.send(message);
            log.info("Verification code emailed to {}", email);
        } catch (MailException e) {
            // The reply to the app stays "success" (it must not reveal anything), so the reason is logged here.
            log.error("Could not email the verification code to {}: {}", email, e.getMessage());
        }
    }
}
