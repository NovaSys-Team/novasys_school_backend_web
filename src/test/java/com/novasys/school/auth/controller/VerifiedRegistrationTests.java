package com.novasys.school.auth.controller;

import com.novasys.school.auth.entity.EmailVerificationCode;
import com.novasys.school.auth.repository.EmailVerificationCodeRepository;
import com.novasys.school.auth.service.VerificationCodeMailer;
import com.novasys.school.entity.User;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POST /api/auth/register needs an email verified with a code (POST /api/auth/verify-code) in the
 * last 30 minutes, and each verification creates one account only. Uses the real send-code and
 * verify-code endpoints; only the mailer is replaced, so the test can read the code.
 */
@SpringBootTest
@Transactional
class VerifiedRegistrationTests {

    private static final String EMAIL = "new.parent@example.com";
    private static final String VERIFY_FIRST = "Please verify your email address first: request a code, "
            + "enter it, and then create your account within 30 minutes.";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationCodeRepository codeRepository;

    @MockitoBean
    private VerificationCodeMailer mailer;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void registeringWithoutVerifyingIsRefusedAndNothingIsSaved() throws Exception {
        register(EMAIL)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is(VERIFY_FIRST)));

        assertThat(userRepository.existsByEmailIgnoreCase(EMAIL)).isFalse();
    }

    @Test
    void aCodeThatWasSentButNotEnteredIsNotEnough() throws Exception {
        sendCode(EMAIL);
        verifyCode(EMAIL, wrongCode(lastEmailedCode(EMAIL))).andExpect(status().isBadRequest());

        register(EMAIL)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is(VERIFY_FIRST)));
        assertThat(userRepository.existsByEmailIgnoreCase(EMAIL)).isFalse();
    }

    @Test
    void verifyingThenRegisteringWorksAndMarksTheEmailVerified() throws Exception {
        verifyEmail(EMAIL);

        register("  New.Parent@Example.COM ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.email", is(EMAIL)));

        User saved = userRepository.findByEmailIgnoreCase(EMAIL).orElseThrow();
        assertThat(saved.isEmailVerified()).isTrue();
        assertThat(codeRepository.findAll())
                .filteredOn(code -> code.getEmail().equals(EMAIL))
                .singleElement()
                .satisfies(code -> assertThat(code.getConsumedAt()).isNotNull());
    }

    @Test
    void oneVerificationCannotBeUsedForASecondRegistration() throws Exception {
        verifyEmail(EMAIL);
        register(EMAIL).andExpect(status().isCreated());

        // Straight away: refused as "verify first", not even "Email already in use".
        register(EMAIL)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is(VERIFY_FIRST)));

        // Even if that account were gone, the used verification still cannot create another one.
        userRepository.delete(userRepository.findByEmailIgnoreCase(EMAIL).orElseThrow());
        userRepository.flush();
        register(EMAIL)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is(VERIFY_FIRST)));
        assertThat(userRepository.existsByEmailIgnoreCase(EMAIL)).isFalse();
    }

    @Test
    void aVerificationOlderThan30MinutesIsRefused() throws Exception {
        verifyEmail(EMAIL);
        setVerifiedAt(EMAIL, Instant.now().minus(Duration.ofMinutes(31)));

        register(EMAIL)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is(VERIFY_FIRST)));
        assertThat(userRepository.existsByEmailIgnoreCase(EMAIL)).isFalse();
    }

    @Test
    void aVerificationFrom29MinutesAgoStillWorks() throws Exception {
        verifyEmail(EMAIL);
        setVerifiedAt(EMAIL, Instant.now().minus(Duration.ofMinutes(29)));

        register(EMAIL).andExpect(status().isCreated());
    }

    @Test
    void verifyingOneEmailDoesNotAllowRegisteringAnother() throws Exception {
        verifyEmail(EMAIL);

        register("someone.else@example.com")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is(VERIFY_FIRST)));
        assertThat(userRepository.existsByEmailIgnoreCase("someone.else@example.com")).isFalse();
    }

    // ---------- helpers ----------

    private void verifyEmail(String email) throws Exception {
        sendCode(email).andExpect(status().isOk());
        verifyCode(email, lastEmailedCode(email)).andExpect(status().isOk());
    }

    private void setVerifiedAt(String email, Instant when) {
        EmailVerificationCode code = codeRepository.findAll().stream()
                .filter(c -> c.getEmail().equals(email) && c.getVerifiedAt() != null)
                .findFirst().orElseThrow();
        code.setVerifiedAt(when);
        codeRepository.saveAndFlush(code);
    }

    private ResultActions register(String email) throws Exception {
        String body = """
                {"fullName":"New Parent","email":"%s","password":"made-up-pass-1","role":"PARENT"}
                """.formatted(email);
        return mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions sendCode(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/send-code").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\"}".formatted(email)));
    }

    private ResultActions verifyCode(String email, String code) throws Exception {
        return mockMvc.perform(post("/api/auth/verify-code").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"code\":\"%s\"}".formatted(email, code)));
    }

    private String lastEmailedCode(String email) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mailer, atLeastOnce()).send(eq(email), code.capture(), any());
        return code.getValue();
    }

    private static String wrongCode(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }
}
