package com.novasys.school.controller.web.admin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminAuthController.class)
class AdminAuthControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void signInPageIsServed() throws Exception {
        mockMvc.perform(get("/admin/sign-in"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/sign-in"));
    }

    @Test
    void theFormPostsToTheSignInUrl() throws Exception {
        mockMvc.perform(get("/admin/sign-in"))
                .andExpect(content().string(containsString("action=\"/admin/sign-in\"")))
                .andExpect(content().string(not(containsString("data-success-url"))))
                .andExpect(content().string(containsString("<p class=\"signin__status\" id=\"form-status\" role=\"status\" aria-live=\"polite\"></p>")));
    }

    @Test
    void aFailedSignInShowsAnError() throws Exception {
        mockMvc.perform(get("/admin/sign-in").param("error", "true"))
                .andExpect(content().string(containsString("data-tone=\"error\">That email or password isn&#39;t right.</p>")));
    }

    @Test
    void signingOutShowsAConfirmation() throws Exception {
        mockMvc.perform(get("/admin/sign-in").param("signed-out", "true"))
                .andExpect(content().string(containsString("data-tone=\"info\">You have signed out.</p>")));
    }
}
