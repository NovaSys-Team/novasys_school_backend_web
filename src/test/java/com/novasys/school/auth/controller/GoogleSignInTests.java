package com.novasys.school.auth.controller;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GooglePublicKeysManager;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.json.webtoken.JsonWebSignature;
import com.novasys.school.auth.repository.EmailVerificationCodeRepository;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POST /api/auth/google. Google is never called: the tests sign their own Google-style ID tokens
 * with a test RSA key, and Google's key download (GooglePublicKeysManager) is replaced by a mock
 * that returns the test public key. Everything else - signature, expiry, issuer and audience
 * checks - is Google's real library code.
 */
@SpringBootTest(properties = "novasys.google.client-id=" + GoogleSignInTests.CLIENT_ID)
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class GoogleSignInTests {

    static final String CLIENT_ID = "test-web-client-123.apps.googleusercontent.com";
    private static final String GOOGLE_EMAIL = "google.parent@example.com";
    private static final String INVALID_TOKEN =
            "Google sign-in failed: the Google token is not valid. Please try again.";

    private static final KeyPair GOOGLE_KEY = newRsaKey();
    private static final KeyPair OTHER_KEY = newRsaKey();

    @MockitoBean
    private GooglePublicKeysManager googleKeys;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EmailVerificationCodeRepository codeRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(googleKeys.getPublicKeys()).thenReturn(List.of(GOOGLE_KEY.getPublic()));
    }

    // ---------- new users ----------

    @Test
    void aNewUserWithARoleIsCreatedVerifiedAndSignedIn() throws Exception {
        String reply = google(token(p -> { }), "parent")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is("Registration successful")))
                .andExpect(jsonPath("$.data.token", not(emptyOrNullString())))
                .andExpect(jsonPath("$.data.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.data.expiresAt", not(emptyOrNullString())))
                .andExpect(jsonPath("$.data.email", is(GOOGLE_EMAIL)))
                .andExpect(jsonPath("$.data.fullName", is("Google Parent")))
                .andExpect(jsonPath("$.data.role", is("PARENT")))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        User saved = userRepository.findByEmailIgnoreCase(GOOGLE_EMAIL).orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.PARENT);
        assertThat(saved.getFullName()).isEqualTo("Google Parent");
        assertThat(saved.isEmailVerified()).isTrue();
        assertThat(saved.getPassword()).startsWith("$2"); // a BCrypt hash, never empty

        // The token works like a normal login token.
        String jwt = objectMapper.readTree(reply).path("data").path("token").asString();
        mockMvc.perform(get("/api/parent/me").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email", is(GOOGLE_EMAIL)));
    }

    @Test
    void googleSignUpNeedsNoEmailCode() throws Exception {
        // Google has already verified the email: no send-code / verify-code was ever done.
        assertThat(codeRepository.findAll()).noneMatch(code -> code.getEmail().equals(GOOGLE_EMAIL));

        google(token(p -> { }), "PARENT")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email", is(GOOGLE_EMAIL)));

        assertThat(userRepository.findByEmailIgnoreCase(GOOGLE_EMAIL))
                .hasValueSatisfying(user -> assertThat(user.isEmailVerified()).isTrue());
    }

    @Test
    void aNewDriverCanBeCreatedToo() throws Exception {
        google(token(p -> p.setEmail("google.driver@example.com")), "DRIVER")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role", is("DRIVER")));

        assertThat(userRepository.findByEmailIgnoreCase("google.driver@example.com"))
                .hasValueSatisfying(user -> assertThat(user.getRole()).isEqualTo(Role.DRIVER));
    }

    @Test
    void aGoogleUserCanNeverSignInWithAPassword() throws Exception {
        google(token(p -> { }), "PARENT").andExpect(status().isCreated());

        for (String guess : List.of("x", "null", "password", GOOGLE_EMAIL, "google")) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("email", GOOGLE_EMAIL, "password", guess))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message", is("Invalid email or password")));
        }
    }

    @Test
    void aNewUserWithoutARoleIsAskedForOneAndNothingIsCreated() throws Exception {
        google(token(p -> { }), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is("Choose PARENT or DRIVER to finish creating your account.")))
                .andExpect(jsonPath("$.data.roleRequired", is(true)))
                .andExpect(jsonPath("$.data.email", is(GOOGLE_EMAIL)))
                .andExpect(jsonPath("$.data.fullName", is("Google Parent")))
                .andExpect(jsonPath("$.data.token").doesNotExist());

        google(token(p -> { }), "  ").andExpect(jsonPath("$.data.roleRequired", is(true)));
        assertThat(userRepository.findByEmailIgnoreCase(GOOGLE_EMAIL)).isEmpty();
    }

    @Test
    void aNewUserCannotChooseAdmin() throws Exception {
        google(token(p -> { }), "ADMIN")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message",
                        is("ADMIN accounts cannot be registered. Role must be PARENT or DRIVER.")));

        assertThat(userRepository.findByEmailIgnoreCase(GOOGLE_EMAIL)).isEmpty();
    }

    @Test
    void anUnknownRoleIsRejected() throws Exception {
        google(token(p -> { }), "TEACHER")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Role must be PARENT or DRIVER.")));
    }

    @Test
    void withoutANameTheStartOfTheEmailIsUsed() throws Exception {
        google(token(p -> p.set("name", null)), "PARENT")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fullName", is("google.parent")));
    }

    // ---------- existing users ----------

    @Test
    void anExistingParentIsSignedInWithTheSameLoginResponse() throws Exception {
        User parent = saveUser("Google.Parent@Example.com", Role.PARENT);
        long usersBefore = userRepository.count();

        google(token(p -> p.setEmail("GOOGLE.PARENT@example.COM")), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is("Login successful")))
                .andExpect(jsonPath("$.data.token", not(emptyOrNullString())))
                .andExpect(jsonPath("$.data.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.data.id", is(parent.getId().intValue())))
                .andExpect(jsonPath("$.data.fullName", is("Existing Person")))
                .andExpect(jsonPath("$.data.role", is("PARENT")))
                .andExpect(jsonPath("$.data.roleRequired").doesNotExist());

        assertThat(userRepository.count()).isEqualTo(usersBefore);
        User after = userRepository.findByEmailIgnoreCase(GOOGLE_EMAIL).orElseThrow();
        assertThat(after.isEmailVerified()).isTrue();
        // Their own password still works.
        assertThat(passwordEncoder.matches("existing-pass-1", after.getPassword())).isTrue();
    }

    @Test
    void anExistingDriverKeepsTheirRoleWhateverRoleIsSent() throws Exception {
        saveUser(GOOGLE_EMAIL, Role.DRIVER);

        google(token(p -> { }), "PARENT")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role", is("DRIVER")));
    }

    @Test
    void anExistingAdminIsSentToTheAdminWebPage() throws Exception {
        saveUser(GOOGLE_EMAIL, Role.ADMIN);

        google(token(p -> { }), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Admin accounts must sign in on the admin web page.")))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    // ---------- bad tokens ----------

    @Test
    void somethingThatIsNotATokenIsRejected() throws Exception {
        google("not-a-google-token", "PARENT")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is(INVALID_TOKEN)));
        assertThat(userRepository.findByEmailIgnoreCase(GOOGLE_EMAIL)).isEmpty();
    }

    @Test
    void aTokenNotSignedByGoogleIsRejected() throws Exception {
        google(token(OTHER_KEY.getPrivate(), p -> { }), "PARENT")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is(INVALID_TOKEN)));
        assertThat(userRepository.findByEmailIgnoreCase(GOOGLE_EMAIL)).isEmpty();
    }

    @Test
    void aTokenChangedAfterSigningIsRejected() throws Exception {
        String good = token(p -> { });
        String forged = token(OTHER_KEY.getPrivate(), p -> p.setEmail("someone.else@example.com"));
        String[] g = good.split("\\.");
        String[] f = forged.split("\\.");
        google(g[0] + "." + f[1] + "." + g[2], "PARENT")
                .andExpect(status().isUnauthorized());
        assertThat(userRepository.findByEmailIgnoreCase("someone.else@example.com")).isEmpty();
    }

    @Test
    void aTokenForAnotherAppIsRejected() throws Exception {
        google(token(p -> p.setAudience("some-other-app.apps.googleusercontent.com")), "PARENT")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is(INVALID_TOKEN)));
        assertThat(userRepository.findByEmailIgnoreCase(GOOGLE_EMAIL)).isEmpty();
    }

    @Test
    void aTokenFromAnotherIssuerIsRejected() throws Exception {
        google(token(p -> p.setIssuer("https://evil.example.com")), "PARENT")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anExpiredTokenIsRejected() throws Exception {
        long hourAgo = Instant.now().minusSeconds(3600).getEpochSecond();
        google(token(p -> p.setIssuedAtTimeSeconds(hourAgo - 3600).setExpirationTimeSeconds(hourAgo)), "PARENT")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is(INVALID_TOKEN)));
    }

    @Test
    void anUnverifiedGoogleEmailIsRejected() throws Exception {
        google(token(p -> p.setEmailVerified(false)), "PARENT")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Your Google email address is not verified. "
                        + "Verify it with Google, or sign up with email and password.")));
        google(token(p -> p.setEmailVerified(null)), "PARENT")
                .andExpect(status().isForbidden());

        assertThat(userRepository.findByEmailIgnoreCase(GOOGLE_EMAIL)).isEmpty();
    }

    @Test
    void anUnverifiedEmailCannotSignIntoAnExistingAccount() throws Exception {
        saveUser(GOOGLE_EMAIL, Role.PARENT);
        google(token(p -> p.setEmailVerified(false)), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void aMissingTokenIsABadRequest() throws Exception {
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"PARENT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("idToken: Google ID token is required")));
    }

    @Test
    void whenGoogleCannotBeReachedTheAnswerIsAClean503() throws Exception {
        when(googleKeys.getPublicKeys()).thenThrow(new IOException("connect timed out"));

        google(token(p -> { }), "PARENT")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Could not check the Google sign-in right now. Please try again.")));
    }

    @Test
    void neitherTheClientIdNorTheTokenIsLogged(CapturedOutput output) throws Exception {
        String idToken = token(p -> { });
        google(idToken, "PARENT").andExpect(status().isCreated());
        google("not-a-google-token", "PARENT").andExpect(status().isUnauthorized());

        assertThat(output.getAll()).doesNotContain(CLIENT_ID).doesNotContain(idToken);
    }

    // ---------- helpers ----------

    private User saveUser(String email, Role role) {
        return userRepository.saveAndFlush(User.builder()
                .email(email.toLowerCase())
                .password(passwordEncoder.encode("existing-pass-1"))
                .fullName("Existing Person")
                .role(role)
                .build());
    }

    private ResultActions google(String idToken, String role) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("idToken", idToken);
        if (role != null) {
            body.put("role", role);
        }
        return mockMvc.perform(post("/api/auth/google")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(body)));
    }

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    private static String token(Consumer<GoogleIdToken.Payload> changes) throws Exception {
        return token(GOOGLE_KEY.getPrivate(), changes);
    }

    /** A Google-style ID token: valid for our client ID unless the test changes something. */
    private static String token(PrivateKey signingKey, Consumer<GoogleIdToken.Payload> changes) throws Exception {
        long now = Instant.now().getEpochSecond();
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload()
                .setIssuer("https://accounts.google.com")
                .setAudience(CLIENT_ID)
                .setSubject("110169484474386276334")
                .setEmail(GOOGLE_EMAIL)
                .setEmailVerified(true)
                .setIssuedAtTimeSeconds(now)
                .setExpirationTimeSeconds(now + 3600);
        payload.set("name", "Google Parent");
        changes.accept(payload);
        JsonWebSignature.Header header = new JsonWebSignature.Header()
                .setAlgorithm("RS256")
                .setType("JWT")
                .setKeyId("test-key");
        return JsonWebSignature.signUsingRsaSha256(signingKey, GsonFactory.getDefaultInstance(), header, payload);
    }

    private static KeyPair newRsaKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
