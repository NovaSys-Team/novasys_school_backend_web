package com.novasys.school.config;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class AdminSignInTests {

    private static final String ADMIN_EMAIL = "test.admin@example.com";
    private static final String PARENT_EMAIL = "test.parent@example.com";
    private static final String PASSWORD = "made-up-pass-1";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        save(ADMIN_EMAIL, Role.ADMIN);
        save(PARENT_EMAIL, Role.PARENT);
    }

    @Test
    void theRightLoginGoesToTheDashboard() throws Exception {
        mockMvc.perform(post("/admin/sign-in").with(csrf())
                        .param("email", " Test.Admin@Example.com ")
                        .param("password", PASSWORD))
                .andExpect(redirectedUrl("/admin/dashboard"))
                .andExpect(authenticated().withUsername(ADMIN_EMAIL).withRoles("ADMIN"));
    }

    @Test
    void keepMeSignedInSetsARememberMeCookie() throws Exception {
        mockMvc.perform(post("/admin/sign-in").with(csrf())
                        .param("email", ADMIN_EMAIL)
                        .param("password", PASSWORD)
                        .param("keep", "on"))
                .andExpect(redirectedUrl("/admin/dashboard"))
                .andExpect(cookie().exists("remember-me"));
    }

    @Test
    void aWrongPasswordFails() throws Exception {
        mockMvc.perform(post("/admin/sign-in").with(csrf())
                        .param("email", ADMIN_EMAIL)
                        .param("password", "not-the-password"))
                .andExpect(redirectedUrl("/admin/sign-in?error=true"))
                .andExpect(unauthenticated());

        mockMvc.perform(get("/admin/sign-in").param("error", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("That email or password isn&#39;t right.")));
    }

    @Test
    void aParentCannotSignIn() throws Exception {
        mockMvc.perform(post("/admin/sign-in").with(csrf())
                        .param("email", PARENT_EMAIL)
                        .param("password", PASSWORD))
                .andExpect(redirectedUrl("/admin/sign-in?error=true"))
                .andExpect(unauthenticated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/admin/dashboard", "/admin/students", "/admin/drivers/verification", "/admin/reports"})
    void everyAdminPageNeedsAnAdmin(String page) throws Exception {
        mockMvc.perform(get(page))
                .andExpect(redirectedUrl("/admin/sign-in"));

        mockMvc.perform(get(page).with(user(ADMIN_EMAIL).roles("ADMIN")))
                .andExpect(status().isOk());

        mockMvc.perform(get(page).with(user(PARENT_EMAIL).roles("PARENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void theSignInPageIsOpenAndCarriesACsrfToken() throws Exception {
        mockMvc.perform(get("/admin/sign-in"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    void signOutWorks() throws Exception {
        mockMvc.perform(post("/admin/sign-out").with(csrf()).with(user(ADMIN_EMAIL).roles("ADMIN")))
                .andExpect(redirectedUrl("/admin/sign-in?signed-out=true"))
                .andExpect(unauthenticated());

        mockMvc.perform(get("/admin/sign-in").param("signed-out", "true"))
                .andExpect(content().string(containsString("You have signed out.")));
    }

    @Test
    void theSignOutFormIsOnAdminPages() throws Exception {
        mockMvc.perform(get("/admin/dashboard").with(user(ADMIN_EMAIL).roles("ADMIN")))
                .andExpect(content().string(containsString("<form id=\"sign-out-form\" method=\"post\" action=\"/admin/sign-out\" hidden>")))
                .andExpect(content().string(containsString("type=\"submit\" form=\"sign-out-form\"")));
    }

    @Test
    void aPostWithoutACsrfTokenIsRejected() throws Exception {
        mockMvc.perform(post("/admin/sign-in")
                        .param("email", ADMIN_EMAIL)
                        .param("password", PASSWORD))
                .andExpect(status().isForbidden())
                .andExpect(unauthenticated());

        mockMvc.perform(post("/admin/sign-out").with(user(ADMIN_EMAIL).roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void pagesOutsideAdminDoNotUseTheAdminSignIn() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/tracking/location")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    private void save(String email, Role role) {
        userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test " + role)
                .role(role)
                .build());
    }
}
