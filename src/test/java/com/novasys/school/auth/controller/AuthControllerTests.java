package com.novasys.school.auth.controller;

import com.novasys.school.auth.entity.EmailVerificationCode;
import com.novasys.school.auth.repository.EmailVerificationCodeRepository;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class AuthControllerTests {

    private static final String PARENT_EMAIL = "test.parent@example.com";
    private static final String ADMIN_EMAIL = "test.admin@example.com";
    private static final String PASSWORD = "made-up-pass-1";
    private static final String INVALID_LOGIN = "Invalid email or password";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EmailVerificationCodeRepository codeRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // ---------- register ----------

    @Test
    void registeringCreatesAParentWithALowercaseEmailAndNoPasswordInTheReply() throws Exception {
        verifiedEmail(PARENT_EMAIL);
        register("Test Parent", "Test.Parent@Example.COM", PASSWORD, "+94770000001", "PARENT")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.email", is(PARENT_EMAIL)))
                .andExpect(jsonPath("$.data.role", is("PARENT")))
                .andExpect(jsonPath("$.data.fullName", is("Test Parent")))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        User saved = userRepository.findByEmailIgnoreCase(PARENT_EMAIL).orElseThrow();
        assertThat(saved.getEmail()).isEqualTo(PARENT_EMAIL);
        assertThat(saved.getRole()).isEqualTo(Role.PARENT);
        assertThat(saved.getPassword()).isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, saved.getPassword())).isTrue();
        assertThat(saved.isEmailVerified()).isTrue();
    }

    @Test
    void spacesAroundTheEmailAreRemovedBeforeRegistering() throws Exception {
        verifiedEmail(PARENT_EMAIL);
        register("Test Parent", "  Test.Parent@Example.COM  ", PASSWORD, "+94770000001", "PARENT")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email", is(PARENT_EMAIL)));

        assertThat(userRepository.findByEmailIgnoreCase(PARENT_EMAIL))
                .hasValueSatisfying(user -> assertThat(user.getEmail()).isEqualTo(PARENT_EMAIL));
    }

    @Test
    void thePhoneCanBeLeftOutOrBlank() throws Exception {
        verifiedEmail("no.phone@example.com");
        verifiedEmail("blank.phone@example.com");
        postRegister("""
                {"fullName":"No Phone","email":"no.phone@example.com","password":"%s","role":"PARENT"}
                """.formatted(PASSWORD))
                .andExpect(status().isCreated());
        register("Blank Phone", "blank.phone@example.com", PASSWORD, "   ", "PARENT")
                .andExpect(status().isCreated());

        assertThat(userRepository.findByEmailIgnoreCase("no.phone@example.com").orElseThrow().getPhone()).isNull();
        assertThat(userRepository.findByEmailIgnoreCase("blank.phone@example.com").orElseThrow().getPhone()).isNull();
    }

    @Test
    void aGivenPhoneIsKeptWhenValid() throws Exception {
        verifiedEmail("spaced.phone@example.com");
        register("Spaced Phone", "spaced.phone@example.com", PASSWORD, " +94 (77) 123-4567 ", "PARENT")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.phone", is("+94 (77) 123-4567")));
    }

    @Test
    void aGivenPhoneMustStillBeValid() throws Exception {
        for (String badPhone : new String[] {"abc", "12345", "+94 77 12x 4567", "1234567890123456"}) {
            register("Bad Phone", "bad.phone@example.com", PASSWORD, badPhone, "PARENT")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", is("phone: Phone must be a valid mobile number")));
        }
        assertThat(userRepository.existsByEmailIgnoreCase("bad.phone@example.com")).isFalse();
    }

    @Test
    void aDuplicateEmailIsRejectedWhateverItsCase() throws Exception {
        save(PARENT_EMAIL, Role.PARENT);
        verifiedEmail(PARENT_EMAIL);
        long count = userRepository.count();

        register("Someone Else", "TEST.PARENT@example.com", PASSWORD, "+94770000002", "PARENT")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Email already in use")));

        assertThat(userRepository.count()).isEqualTo(count);
    }

    @Test
    void aPasswordShorterThanEightCharactersIsRejected() throws Exception {
        register("Short Pass", "short.pass@example.com", "abc1234", "+94770000003", "PARENT")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("password")));

        assertThat(userRepository.existsByEmailIgnoreCase("short.pass@example.com")).isFalse();
    }

    @Test
    void aPasswordLongerThan72BytesIsACleanBadRequestNotACrash() throws Exception {
        String fortyAccentedLetters = "\u00e9".repeat(40); // 40 characters, 80 bytes

        register("Multibyte Test", "multibyte.test@example.com", fortyAccentedLetters, "+94770000004", "PARENT")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("at most 72 bytes")));

        assertThat(userRepository.existsByEmailIgnoreCase("multibyte.test@example.com")).isFalse();
    }

    @Test
    void anAdminAccountCannotBeRegistered() throws Exception {
        register("Fake Admin", "fake.admin@example.com", PASSWORD, "+94770000005", "ADMIN")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("ADMIN accounts cannot be registered")));

        assertThat(userRepository.existsByEmailIgnoreCase("fake.admin@example.com")).isFalse();
    }

    // ---------- login ----------

    @Test
    void theRightLoginReturnsATokenAndNoPassword() throws Exception {
        User parent = save(PARENT_EMAIL, Role.PARENT);

        login(" Test.Parent@Example.com ", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.data.expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.data.id", is(parent.getId().intValue())))
                .andExpect(jsonPath("$.data.email", is(PARENT_EMAIL)))
                .andExpect(jsonPath("$.data.role", is("PARENT")))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void aWrongPasswordFails() throws Exception {
        save(PARENT_EMAIL, Role.PARENT);

        login(PARENT_EMAIL, "not-the-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is(INVALID_LOGIN)))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void anUnknownEmailGetsTheSameAnswerAsAWrongPassword() throws Exception {
        save(PARENT_EMAIL, Role.PARENT);

        String wrongPassword = login(PARENT_EMAIL, "not-the-password")
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        String unknownEmail = login("nobody@example.com", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is(INVALID_LOGIN)))
                .andReturn().getResponse().getContentAsString();

        assertThat(withoutTimestamp(unknownEmail)).isEqualTo(withoutTimestamp(wrongPassword));
    }

    @Test
    void anAdminCannotLogInHere() throws Exception {
        save(ADMIN_EMAIL, Role.ADMIN);

        login(ADMIN_EMAIL, PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("admin web page")))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void anAdminWithAWrongPasswordGetsTheNormalAnswer() throws Exception {
        save(ADMIN_EMAIL, Role.ADMIN);

        login(ADMIN_EMAIL, "not-the-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is(INVALID_LOGIN)));
    }

    /** Records a verification of this email, as a correct POST /api/auth/verify-code does. */
    private void verifiedEmail(String email) {
        Instant now = Instant.now();
        codeRepository.saveAndFlush(EmailVerificationCode.builder()
                .email(email)
                .codeHash("not-used-in-this-test")
                .expiresAt(now.plusSeconds(600))
                .attempts(0)
                .used(true)
                .createdAt(now)
                .verifiedAt(now)
                .build());
    }

    private ResultActions register(String fullName, String email, String password, String phone, String role)
            throws Exception {
        String body = """
                {"fullName":"%s","email":"%s","password":"%s","phone":"%s","role":"%s"}
                """.formatted(fullName, email, password, phone, role);
        return postRegister(body);
    }

    private ResultActions postRegister(String body) throws Exception {
        return mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions login(String email, String password) throws Exception {
        String body = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String withoutTimestamp(String json) {
        return json.replaceAll("\"timestamp\":\"[^\"]*\"", "");
    }

    private User save(String email, Role role) {
        return userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test " + role)
                .phone("+94770000000")
                .role(role)
                .build());
    }
}
