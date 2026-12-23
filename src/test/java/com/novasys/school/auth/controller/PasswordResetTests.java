package com.novasys.school.auth.controller;

import com.novasys.school.auth.entity.CodePurpose;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POST /api/auth/forgot-password and POST /api/auth/reset-password. The mailer is replaced so the
 * test can read the code. The reset email is sent in the background, so the tests wait for it.
 */
@SpringBootTest
@Transactional
class PasswordResetTests {

    private static final String EMAIL = "reset.parent@example.com";
    private static final String OLD_PASSWORD = "old-password-1";
    private static final String NEW_PASSWORD = "new-password-2";
    private static final String CODE_SENT = "If an account exists for this email address, a 6-digit password "
            + "reset code has been sent to it. It is valid for 15 minutes.";
    private static final String PASSWORD_CHANGED = "Your password has been changed. You can now sign in with it.";
    private static final String NO_CODE = "No code was sent to this email. Please request a new code.";
    private static final String CODE_USED = "This code has already been used. Please request a new code.";
    private static final String CODE_EXPIRED = "This code has expired. Please request a new code.";
    private static final String TOO_MANY_ATTEMPTS = "Too many wrong attempts. Please request a new code.";
    private static final Duration MAIL_WAIT = Duration.ofSeconds(3);

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationCodeRepository codeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private VerificationCodeMailer mailer;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // ---------- success ----------

    @Test
    void theRightCodeSetsTheNewPasswordAndTheOldOneStopsWorking() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);

        forgot("  Reset.Parent@Example.COM ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is(CODE_SENT)));
        String code = emailedResetCode(EMAIL);

        reset(EMAIL, code, NEW_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is(PASSWORD_CHANGED)));

        login(EMAIL, NEW_PASSWORD).andExpect(status().isOk());
        login(EMAIL, OLD_PASSWORD).andExpect(status().isUnauthorized());
        User user = userRepository.findByEmailIgnoreCase(EMAIL).orElseThrow();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, user.getPassword())).isTrue();
        assertThat(user.isEmailVerified()).isTrue();
    }

    @Test
    void theResetCodeIsStoredOnlyAsAHashAndLasts15Minutes() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        forgot(EMAIL);
        String code = emailedResetCode(EMAIL);

        EmailVerificationCode row = resetCodeRow(EMAIL);
        assertThat(row.getCodeHash()).isNotEqualTo(code).doesNotContain(code);
        assertThat(passwordEncoder.matches(code, row.getCodeHash())).isTrue();
        assertThat(Duration.between(row.getCreatedAt(), row.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void aTokenIssuedBeforeTheResetStillWorksUntilItExpires() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        String oldToken = objectMapper.readTree(login(EMAIL, OLD_PASSWORD)
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString())
                .path("data").path("token").asString();

        forgot(EMAIL);
        reset(EMAIL, emailedResetCode(EMAIL), NEW_PASSWORD).andExpect(status().isOk());

        // JWTs are not stored on the server: a token stays valid until its 24-hour expiry.
        mockMvc.perform(get("/api/parent/me").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isOk());
    }

    // ---------- wrong, expired, used, too many attempts ----------

    @Test
    void aWrongCodeIsRefusedAndThePasswordStaysTheSame() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        forgot(EMAIL);
        String code = emailedResetCode(EMAIL);

        reset(EMAIL, wrongCode(code), NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Wrong code. You have 4 attempts left.")));

        login(EMAIL, OLD_PASSWORD).andExpect(status().isOk());
        login(EMAIL, NEW_PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void anExpiredCodeIsRefused() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        forgot(EMAIL);
        String code = emailedResetCode(EMAIL);
        EmailVerificationCode row = resetCodeRow(EMAIL);
        row.setExpiresAt(Instant.now().minusSeconds(1));
        codeRepository.saveAndFlush(row);

        reset(EMAIL, code, NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is(CODE_EXPIRED)));
        login(EMAIL, OLD_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void aCodeCannotBeUsedTwice() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        forgot(EMAIL);
        String code = emailedResetCode(EMAIL);
        reset(EMAIL, code, NEW_PASSWORD).andExpect(status().isOk());

        reset(EMAIL, code, "third-password-3")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is(CODE_USED)));
        login(EMAIL, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void afterFiveWrongTriesEvenTheRightCodeIsRefused() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        forgot(EMAIL);
        String code = emailedResetCode(EMAIL);

        for (int i = 1; i <= 4; i++) {
            reset(EMAIL, wrongCode(code), NEW_PASSWORD).andExpect(status().isBadRequest());
        }
        reset(EMAIL, wrongCode(code), NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is(TOO_MANY_ATTEMPTS)));
        reset(EMAIL, code, NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is(TOO_MANY_ATTEMPTS)));

        login(EMAIL, OLD_PASSWORD).andExpect(status().isOk());
    }

    // ---------- unknown emails and admins ----------

    @Test
    void anUnknownEmailGetsTheSameRepliesAndNoEmail() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        String unknown = "nobody@example.com";

        String known = forgot(EMAIL).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String other = forgot(unknown).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(withoutTimestamp(other)).isEqualTo(withoutTimestamp(known));

        verify(mailer, after(500).never()).sendPasswordReset(eq(unknown), anyString(), any());
        assertThat(userRepository.existsByEmailIgnoreCase(unknown)).isFalse();

        // A guess afterwards gets the same answer as for a real account.
        String knownWrong = reset(EMAIL, wrongCode(emailedResetCode(EMAIL)), NEW_PASSWORD)
                .andReturn().getResponse().getContentAsString();
        String unknownWrong = reset(unknown, "123456", NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertThat(withoutTimestamp(unknownWrong)).isEqualTo(withoutTimestamp(knownWrong));
    }

    @Test
    void anAdminAccountGetsNoResetEmail() throws Exception {
        saveUser("reset.admin@example.com", OLD_PASSWORD, Role.ADMIN);

        forgot("reset.admin@example.com")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is(CODE_SENT)));

        verify(mailer, after(500).never()).sendPasswordReset(anyString(), anyString(), any());
    }

    // ---------- rate limits ----------

    @Test
    void aSecondRequestWithin60SecondsSendsNoNewCode() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);

        forgot(EMAIL).andExpect(status().isOk()).andExpect(jsonPath("$.message", is(CODE_SENT)));
        forgot(EMAIL).andExpect(status().isOk()).andExpect(jsonPath("$.message", is(CODE_SENT)));

        verify(mailer, after(500).times(1)).sendPasswordReset(eq(EMAIL), anyString(), any());
    }

    @Test
    void atMostFiveCodesPerHour() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        Instant now = Instant.now();
        for (int minutesAgo : new int[] {50, 40, 30, 20, 10}) {
            codeRepository.save(resetCode(EMAIL, now.minus(Duration.ofMinutes(minutesAgo))));
        }

        forgot(EMAIL).andExpect(status().isOk()).andExpect(jsonPath("$.message", is(CODE_SENT)));

        verify(mailer, after(500).never()).sendPasswordReset(anyString(), anyString(), any());
    }

    @Test
    void signUpCodesDoNotCountTowardsTheResetLimit() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        sendSignUpCode(EMAIL).andExpect(status().isOk());

        forgot(EMAIL).andExpect(status().isOk());

        emailedResetCode(EMAIL);
    }

    // ---------- password rules ----------

    @Test
    void aNewPasswordShorterThanEightCharactersIsRefusedWithoutUsingTheCode() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        forgot(EMAIL);
        String code = emailedResetCode(EMAIL);

        reset(EMAIL, code, "short12")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("newPassword: New password must be between 8 and 72 characters")));

        EmailVerificationCode row = resetCodeRow(EMAIL);
        assertThat(row.isUsed()).isFalse();
        assertThat(row.getAttempts()).isZero();
        reset(EMAIL, code, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void aNewPasswordOver72BytesIsRefusedWithoutUsingTheCode() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        forgot(EMAIL);
        String code = emailedResetCode(EMAIL);
        String fortyAccentedLetters = "\u00e9".repeat(40); // 40 characters, 80 bytes

        reset(EMAIL, code, fortyAccentedLetters)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message",
                        is("Password is too long: it must be at most 72 bytes "
                                + "(letters such as \u00e9 count as 2 or more bytes).")));

        assertThat(resetCodeRow(EMAIL).isUsed()).isFalse();
        login(EMAIL, OLD_PASSWORD).andExpect(status().isOk());
    }

    // ---------- reset codes and sign-up codes never mix ----------

    @Test
    void aResetCodeCannotVerifyAnEmailForRegistration() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        forgot(EMAIL);
        String resetCode = emailedResetCode(EMAIL);

        mockMvc.perform(post("/api/auth/verify-code").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"code\":\"%s\"}".formatted(EMAIL, resetCode)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is(NO_CODE)));

        // ...and it still works for its own purpose.
        reset(EMAIL, resetCode, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void aSignUpCodeCannotResetAPassword() throws Exception {
        saveUser(EMAIL, OLD_PASSWORD, Role.PARENT);
        sendSignUpCode(EMAIL).andExpect(status().isOk());
        ArgumentCaptor<String> signUpCode = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(eq(EMAIL), signUpCode.capture(), any());

        reset(EMAIL, signUpCode.getValue(), NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is(NO_CODE)));
        login(EMAIL, OLD_PASSWORD).andExpect(status().isOk());
    }

    // ---------- Google accounts ----------

    @Test
    void aGoogleAccountCanSetAPasswordThisWay() throws Exception {
        // Like a Google sign-up: the stored hash is of a random value nobody knows.
        saveUser(EMAIL, UUID.randomUUID().toString(), Role.DRIVER);
        forgot(EMAIL);

        reset(EMAIL, emailedResetCode(EMAIL), NEW_PASSWORD).andExpect(status().isOk());

        login(EMAIL, NEW_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role", is("DRIVER")));
    }

    // ---------- helpers ----------

    private void saveUser(String email, String password, Role role) {
        userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode(password))
                .fullName("Reset Person")
                .role(role)
                .build());
    }

    private EmailVerificationCode resetCodeRow(String email) {
        return codeRepository.findAll().stream()
                .filter(c -> c.getEmail().equals(email) && c.getPurpose() == CodePurpose.PASSWORD_RESET)
                .reduce((first, second) -> second)
                .orElseThrow();
    }

    private static EmailVerificationCode resetCode(String email, Instant createdAt) {
        return EmailVerificationCode.builder()
                .email(email)
                .purpose(CodePurpose.PASSWORD_RESET)
                .codeHash("not-a-real-code")
                .expiresAt(createdAt.plus(Duration.ofMinutes(15)))
                .attempts(0)
                .used(true)
                .createdAt(createdAt)
                .build();
    }

    /** The reset code emailed to this address (the email is sent in the background). */
    private String emailedResetCode(String email) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mailer, timeout(MAIL_WAIT.toMillis())).sendPasswordReset(eq(email), code.capture(), any());
        return code.getValue();
    }

    private ResultActions forgot(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\"}".formatted(email)));
    }

    private ResultActions reset(String email, String code, String newPassword) throws Exception {
        return mockMvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        java.util.Map.of("email", email, "code", code, "newPassword", newPassword))));
    }

    private ResultActions sendSignUpCode(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/send-code").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\"}".formatted(email)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("email", email, "password", password))));
    }

    private static String wrongCode(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    private static String withoutTimestamp(String json) {
        return json.replaceAll("\"timestamp\":\"[^\"]*\"", "");
    }
}
