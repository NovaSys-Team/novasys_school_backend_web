package com.novasys.school.config;

import com.novasys.school.auth.service.JwtService;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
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

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The parent API chain: /api/parent/** needs a valid PARENT token, and every refusal is JSON.
 * A made-up signing secret is set here so the test can also build an expired token.
 */
@SpringBootTest(properties = "novasys.jwt.secret=" + ParentApiSecurityTests.TEST_SECRET)
@Transactional
class ParentApiSecurityTests {

    static final String TEST_SECRET = "made-up-test-secret-0123456789-abcdefghij";

    private static final String PARENT_EMAIL = "test.parent@example.com";
    private static final String DRIVER_EMAIL = "test.driver@example.com";
    private static final String PASSWORD = "made-up-pass-1";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;
    private User parent;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        parent = save(PARENT_EMAIL, Role.PARENT, "+94770000001");
    }

    @Test
    void aParentTokenGivesThatParentsOwnDetails() throws Exception {
        callMe(jwtService.createToken(parent).token())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.id", is(parent.getId().intValue())))
                .andExpect(jsonPath("$.data.fullName", is("Test PARENT")))
                .andExpect(jsonPath("$.data.email", is(PARENT_EMAIL)))
                .andExpect(jsonPath("$.data.phone", is("+94770000001")))
                .andExpect(jsonPath("$.data.role", is("PARENT")))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void theIdComesFromTheTokenNotFromTheRequest() throws Exception {
        User otherParent = save("other.parent@example.com", Role.PARENT, "+94770000009");

        mockMvc.perform(get("/api/parent/me")
                        .param("id", String.valueOf(otherParent.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.createToken(parent).token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id", is(parent.getId().intValue())))
                .andExpect(jsonPath("$.data.email", is(PARENT_EMAIL)));
    }

    @Test
    void noTokenIsA401InJson() throws Exception {
        mockMvc.perform(get("/api/parent/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("Authentication required")));
    }

    @Test
    void aNonsenseTokenIsA401InJson() throws Exception {
        callMe("this.is-not.a-real-token")
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("invalid or has expired")));
    }

    @Test
    void anExpiredTokenIsA401InJson() throws Exception {
        Instant now = Instant.now();
        String expired = Jwts.builder()
                .subject(String.valueOf(parent.getId()))
                .claim(JwtService.CLAIM_EMAIL, PARENT_EMAIL)
                .claim(JwtService.CLAIM_ROLE, Role.PARENT.name())
                .issuedAt(Date.from(now.minus(Duration.ofDays(2))))
                .expiration(Date.from(now.minus(Duration.ofDays(1))))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        callMe(expired)
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("invalid or has expired")));
    }

    @Test
    void aDriverTokenIsA403InJson() throws Exception {
        User driver = save(DRIVER_EMAIL, Role.DRIVER, "+94770000002");

        callMe(jwtService.createToken(driver).token())
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("This endpoint is only for parent accounts.")));
    }

    @Test
    void loginStaysOpenWithoutAToken() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + PARENT_EMAIL + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk());
    }

    private ResultActions callMe(String token) throws Exception {
        return mockMvc.perform(get("/api/parent/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private User save(String email, Role role, String phone) {
        return userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test " + role)
                .phone(phone)
                .role(role)
                .build());
    }
}
