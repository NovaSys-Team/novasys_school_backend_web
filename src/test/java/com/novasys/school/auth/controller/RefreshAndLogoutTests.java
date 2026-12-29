package com.novasys.school.auth.controller;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POST /api/auth/refresh and POST /api/auth/logout over HTTP: both need no Authorization header,
 * because the refresh token in the body is what proves who the caller is.
 */
@SpringBootTest(properties = "novasys.jwt.secret=" + RefreshAndLogoutTests.TEST_SECRET)
@Transactional
class RefreshAndLogoutTests {

    static final String TEST_SECRET = "made-up-test-secret-0123456789-abcdefghij";

    private static final String PARENT_EMAIL = "test.refresh.endpoint@example.com";
    private static final String PASSWORD = "made-up-pass-1";
    private static final String SIGN_IN_AGAIN = "Please sign in again.";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        userRepository.saveAndFlush(User.builder()
                .email(PARENT_EMAIL)
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test Parent")
                .role(Role.PARENT)
                .emailVerified(true)
                .build());
    }

    // ---------- login now hands out a refresh token ----------

    @Test
    void loginReturnsARefreshTokenBesideTheAccessToken() throws Exception {
        login().andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token", is(notNullValue())))
                .andExpect(jsonPath("$.data.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.data.expiresAt", is(notNullValue())))
                .andExpect(jsonPath("$.data.refreshToken", is(notNullValue())))
                .andExpect(jsonPath("$.data.refreshExpiresAt", is(notNullValue())));
    }

    // ---------- refresh ----------

    @Test
    void refreshingReturnsAWorkingAccessTokenAndANewRefreshToken() throws Exception {
        String refreshToken = refreshTokenFromLogin();

        String body = refresh(refreshToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is("Token refreshed")))
                .andExpect(jsonPath("$.data.tokenType", is("Bearer")))
                .andReturn().getResponse().getContentAsString();

        JsonNode data = objectMapper.readTree(body).path("data");
        assertThat(data.path("refreshToken").asString()).isNotEqualTo(refreshToken);

        // The access token it returned really works on a protected endpoint.
        mockMvc.perform(get("/api/parent/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + data.path("token").asString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email", is(PARENT_EMAIL)));
    }

    @Test
    void theOldRefreshTokenStopsWorkingOnceItHasBeenUsedTwice() throws Exception {
        String refreshToken = refreshTokenFromLogin();
        refresh(refreshToken).andExpect(status().isOk());
        // One replay is forgiven as a lost reply; the second is not.
        refresh(refreshToken).andExpect(status().isOk());

        refresh(refreshToken).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is(SIGN_IN_AGAIN)));
    }

    @Test
    void anUnknownRefreshTokenIsRefusedWithoutSayingWhy() throws Exception {
        refresh("made-up-token-that-was-never-issued")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is(SIGN_IN_AGAIN)));
    }

    @Test
    void aMissingRefreshTokenIsABadRequest() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    void refreshingNeedsNoAuthorizationHeaderSoItWorksAfterTheAccessTokenHasExpired() throws Exception {
        // No Authorization header is sent anywhere in this test: that is the point of the endpoint.
        refresh(refreshTokenFromLogin()).andExpect(status().isOk());
    }

    @Test
    void anAccountThatHasBecomeAnAdminCannotRefreshAndItsTokensAreRevoked() throws Exception {
        String refreshToken = refreshTokenFromLogin();
        User user = userRepository.findByEmailIgnoreCase(PARENT_EMAIL).orElseThrow();
        user.setRole(Role.ADMIN);
        userRepository.saveAndFlush(user);

        refresh(refreshToken).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Admin accounts must sign in on the admin web page.")));

        // Put the role back, so the only reason a second refresh fails is the revoking above.
        user.setRole(Role.PARENT);
        userRepository.saveAndFlush(user);
        refresh(refreshToken).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is(SIGN_IN_AGAIN)));
    }

    // ---------- logout ----------

    @Test
    void loggingOutStopsTheRefreshTokenWorking() throws Exception {
        String refreshToken = refreshTokenFromLogin();

        logout(refreshToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is("Signed out")));

        refresh(refreshToken).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is(SIGN_IN_AGAIN)));
    }

    @Test
    void loggingOutTwiceOrWithAnUnknownTokenStillSucceeds() throws Exception {
        String refreshToken = refreshTokenFromLogin();

        logout(refreshToken).andExpect(status().isOk());
        logout(refreshToken).andExpect(status().isOk());
        logout("made-up-token-that-was-never-issued").andExpect(status().isOk());
    }

    @Test
    void loggingOutOneDeviceLeavesTheOtherSignedIn() throws Exception {
        String phone = refreshTokenFromLogin();
        String tablet = refreshTokenFromLogin();

        logout(phone).andExpect(status().isOk());

        refresh(phone).andExpect(status().isUnauthorized());
        refresh(tablet).andExpect(status().isOk());
    }

    // ---------- helpers ----------

    private ResultActions login() throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + PARENT_EMAIL + "\",\"password\":\"" + PASSWORD + "\"}"));
    }

    private String refreshTokenFromLogin() throws Exception {
        String body = login().andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).path("data").path("refreshToken").asString();
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"));
    }

    private ResultActions logout(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"));
    }
}
