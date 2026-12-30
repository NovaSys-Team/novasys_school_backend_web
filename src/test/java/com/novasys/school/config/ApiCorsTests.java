package com.novasys.school.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Browsers may call /api/auth/**, /api/parent/** and /api/tracking/** from local Flutter web (http://localhost:* and
 * http://127.0.0.1:*). Other websites are refused, and admin and WebSocket CORS behaviour
 * is unchanged.
 */
@SpringBootTest
@Transactional
class ApiCorsTests {

    private static final String FLUTTER_WEB = "http://localhost:53000";
    private static final String FLUTTER_WEB_BY_IP = "http://127.0.0.1:61234";

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // ---------- my paths: allowed for local Flutter web ----------

    @Test
    void aBrowserMayAskToPostToLoginFromLocalFlutterWeb() throws Exception {
        preflight("/api/auth/login", FLUTTER_WEB, "POST", "content-type")
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FLUTTER_WEB))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("POST")));
    }

    @Test
    void aBrowserMayAskToCallTheParentApiWithATokenWithoutSendingOneFirst() throws Exception {
        preflight("/api/parent/me", FLUTTER_WEB_BY_IP, "GET", "authorization")
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FLUTTER_WEB_BY_IP))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, containsString("authorization")));
    }

    @Test
    void realRepliesCarryTheHeaderSoTheAppCanReadErrors() throws Exception {
        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.ORIGIN, FLUTTER_WEB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"made-up-pass-1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FLUTTER_WEB));

        mockMvc.perform(get("/api/parent/me").header(HttpHeaders.ORIGIN, FLUTTER_WEB))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FLUTTER_WEB));
    }

    @Test
    void otherWebsitesAreRefused() throws Exception {
        for (String origin : new String[] {"http://evil.example.com", "http://localhost.evil.example.com",
                "https://localhost:53000"}) {
            preflight("/api/auth/login", origin, "POST", "content-type")
                    .andExpect(status().isForbidden())
                    .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        }
    }

    @Test
    void anAnyWebsiteWildcardIsRefusedAtStartup() {
        assertThatThrownBy(() -> new ApiCorsConfig().corsConfigurationSource(new String[] {"http://localhost:*", "*"}))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("\"*\"");
    }

    // ---------- everything else: unchanged ----------

    @Test
    void trackingAnswersLocalFlutterWebButStillNeedsALogin() throws Exception {
        preflight("/api/tracking/trips/1/location/latest", FLUTTER_WEB, "GET", "authorization")
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FLUTTER_WEB));

        mockMvc.perform(get("/api/tracking/trips/1/location/latest").header(HttpHeaders.ORIGIN, FLUTTER_WEB))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FLUTTER_WEB));
    }

    @Test
    void adminPagesGetNoCorsHeaders() throws Exception {
        mockMvc.perform(get("/admin/sign-in").header(HttpHeaders.ORIGIN, FLUTTER_WEB))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

        preflight("/admin/sign-in", FLUTTER_WEB, "POST", "content-type")
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void theWebSocketKeepsItsOwnOriginRules() throws Exception {
        mockMvc.perform(get("/ws/info").header(HttpHeaders.ORIGIN, "http://localhost:3000"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"));

        mockMvc.perform(get("/ws/info").header(HttpHeaders.ORIGIN, FLUTTER_WEB_BY_IP))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    private ResultActions preflight(String path, String origin, String method, String requestHeaders)
            throws Exception {
        return mockMvc.perform(options(path)
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, requestHeaders));
    }
}
