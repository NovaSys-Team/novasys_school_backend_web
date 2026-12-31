package com.novasys.school.auth.controller;

import com.novasys.school.auth.entity.EmailVerificationCode;
import com.novasys.school.auth.repository.EmailVerificationCodeRepository;
import com.novasys.school.auth.service.VerificationCodeMailer;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /api/auth/send-code and POST /api/auth/verify-code. The mailer is replaced so the test can read the code. */
@SpringBootTest
@Transactional
class EmailVerificationTests {

    private static final String EMAIL = "new.parent@example.com";
    private static final String CODE_SENT =
            "If this email address can receive mail, a 6-digit code has been sent to it. It is valid for 10 minutes.";
    private static final String TOO_MANY_ATTEMPTS = "Too many wrong attempts. Please request a new code.";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private EmailVerificationCodeRepository codeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private VerificationCodeMailer mailer;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // ---------- send-code ----------

    @Test
    void sendingACodeStoresOnlyItsHashAndEmailsIt() throws Exception {
        sendCode("  New.Parent@Example.COM ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is(CODE_SENT)));

        String code = lastEmailedCode();
        assertThat(code).matches("[0-9]{6}");

        List<EmailVerificationCode> rows = codeRepository.findAll();
        assertThat(rows).hasSize(1);
        EmailVerificationCode row = rows.getFirst();
        assertThat(row.getEmail()).isEqualTo(EMAIL);
        assertThat(row.getCodeHash()).isNotEqualTo(code).doesNotContain(code);
        assertThat(passwordEncoder.matches(code, row.getCodeHash())).isTrue();
        assertThat(row.getAttempts()).isZero();
        assertThat(row.isUsed()).isFalse();
        assertThat(Duration.between(row.getCreatedAt(), row.getExpiresAt())).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void knownAndUnknownEmailsGetTheSameReply() throws Exception {
        userRepository.save(User.builder()
                .email("test.parent@example.com")
                .password(passwordEncoder.encode("made-up-pass-1"))
                .fullName("Test Parent")
                .role(Role.PARENT)
                .build());

        sendCode("test.parent@example.com")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is(CODE_SENT)));
        sendCode("nobody@example.com")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is(CODE_SENT)));
    }

    @Test
    void onlyOneCodeIsSentPerMinute() throws Exception {
        sendCode(EMAIL).andExpect(status().isOk());
        sendCode(EMAIL)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is(CODE_SENT)));

        assertThat(codeRepository.findAll()).hasSize(1);
        verify(mailer, times(1)).send(eq(EMAIL), anyString(), any());
    }

    @Test
    void atMostFiveCodesAreSentPerHour() throws Exception {
        Instant now = Instant.now();
        for (int minutesAgo = 10; minutesAgo <= 50; minutesAgo += 10) {
            codeRepository.save(oldCode(now.minus(Duration.ofMinutes(minutesAgo))));
        }

        sendCode(EMAIL)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is(CODE_SENT)));

        assertThat(codeRepository.findAll()).hasSize(5);
        verify(mailer, never()).send(anyString(), anyString(), any());
    }

    @Test
    void anInvalidEmailIsRejected() throws Exception {
        sendCode("not-an-email")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("email: Email must be a valid email address")));
    }

    // ---------- verify-code ----------

    @Test
    void theCorrectCodeVerifiesTheEmail() throws Exception {
        sendCode(EMAIL);
        String code = lastEmailedCode();

        verifyCode("New.Parent@Example.com", code)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is("Email verified")));

        assertThat(codeRepository.findAll().getFirst().isUsed()).isTrue();
    }

    @Test
    void aWrongCodeIsRejectedAndCounted() throws Exception {
        sendCode(EMAIL);
        String code = lastEmailedCode();

        verifyCode(EMAIL, wrongCode(code))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Wrong code. You have 4 attempts left.")));

        assertThat(codeRepository.findAll().getFirst().getAttempts()).isEqualTo(1);
        verifyCode(EMAIL, code).andExpect(status().isOk());
    }

    @Test
    void anExpiredCodeIsRejected() throws Exception {
        sendCode(EMAIL);
        String code = lastEmailedCode();
        EmailVerificationCode row = codeRepository.findAll().getFirst();
        row.setExpiresAt(Instant.now().minusSeconds(1));
        codeRepository.saveAndFlush(row);

        verifyCode(EMAIL, code)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("This code has expired. Please request a new code.")));
    }

    @Test
    void aCodeCanBeUsedOnlyOnce() throws Exception {
        sendCode(EMAIL);
        String code = lastEmailedCode();
        verifyCode(EMAIL, code).andExpect(status().isOk());

        verifyCode(EMAIL, code)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("This code has already been used. Please request a new code.")));
    }

    @Test
    void afterFiveWrongAttemptsTheCodeIsDead() throws Exception {
        sendCode(EMAIL);
        String code = lastEmailedCode();
        String wrong = wrongCode(code);

        for (int left = 4; left >= 2; left--) {
            verifyCode(EMAIL, wrong).andExpect(jsonPath("$.message", is("Wrong code. You have " + left + " attempts left.")));
        }
        verifyCode(EMAIL, wrong).andExpect(jsonPath("$.message", is("Wrong code. You have 1 attempt left.")));
        verifyCode(EMAIL, wrong)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is(TOO_MANY_ATTEMPTS)));

        // Even the right code no longer works.
        verifyCode(EMAIL, code)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is(TOO_MANY_ATTEMPTS)));
        assertThat(codeRepository.findAll().getFirst().getAttempts()).isEqualTo(5);
    }

    /** Runs WITHOUT the test transaction, like the real app, so we see what is really saved. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void aWrongAttemptIsSavedEvenThoughAnErrorIsReturned() throws Exception {
        try {
            sendCode(EMAIL);
            String code = lastEmailedCode();

            verifyCode(EMAIL, wrongCode(code)).andExpect(status().isBadRequest());

            assertThat(codeRepository.findAll().getFirst().getAttempts()).isEqualTo(1);
        } finally {
            codeRepository.deleteAll();
        }
    }

    @Test
    void aNewCodeReplacesTheOldOne() throws Exception {
        sendCode(EMAIL);
        String oldCode = lastEmailedCode();
        EmailVerificationCode first = codeRepository.findAll().getFirst();
        first.setCreatedAt(Instant.now().minus(Duration.ofMinutes(2))); // past the 60-second wait
        codeRepository.saveAndFlush(first);

        sendCode(EMAIL);
        String newCode = lastEmailedCode();
        if (!newCode.equals(oldCode)) {
            verifyCode(EMAIL, oldCode).andExpect(status().isBadRequest());
        }
        verifyCode(EMAIL, newCode).andExpect(status().isOk());
    }

    @Test
    void verifyingWithoutAnyCodeIsRejected() throws Exception {
        verifyCode(EMAIL, "123456")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("No code was sent to this email. Please request a new code.")));
    }

    @Test
    void theCodeMustBeSixDigits() throws Exception {
        for (String code : new String[] {"12345", "1234567", "12a456"}) {
            verifyCode(EMAIL, code)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", is("code: Code must be 6 digits")));
        }
    }

    // ---------- helpers ----------

    private ResultActions sendCode(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/send-code")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}"));
    }

    private ResultActions verifyCode(String email, String code) throws Exception {
        return mockMvc.perform(post("/api/auth/verify-code")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"code\":\"" + code + "\"}"));
    }

    /** The code the (replaced) mailer was last asked to send. */
    private String lastEmailedCode() {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mailer, org.mockito.Mockito.atLeastOnce()).send(eq(EMAIL), code.capture(), any());
        return code.getValue();
    }

    private static String wrongCode(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    private EmailVerificationCode oldCode(Instant createdAt) {
        return EmailVerificationCode.builder()
                .email(EMAIL)
                .codeHash(passwordEncoder.encode("000000"))
                .expiresAt(createdAt.plus(Duration.ofMinutes(10)))
                .attempts(0)
                .used(true)
                .createdAt(createdAt)
                .build();
    }
}
