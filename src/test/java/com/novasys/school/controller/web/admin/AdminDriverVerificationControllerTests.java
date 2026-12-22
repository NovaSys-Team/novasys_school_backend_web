package com.novasys.school.controller.web.admin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminDriverVerificationController.class)
class AdminDriverVerificationControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void pageIsRenderedOnceInsideTheLayoutWithItsSidebarLinkActive() throws Exception {
        assertThat(render())
                .containsOnlyOnce("<main")
                .containsOnlyOnce("class=\"admin-sidebar\"")
                .containsOnlyOnce("Check identity, licence and vehicle before a driver can take students.")
                .doesNotContain("class=\"header-actions\"")
                .containsPattern("<a class=\"nav-item\\s+is-active\" data-page=\"driver-verification\" href=\"/admin/drivers/verification\">");
    }

    @Test
    void onlyTheFirstApplicationIsShownInitially() throws Exception {
        assertThat(render())
                .containsPattern("id=\"application-nimal-silva\"(?![^>]*hidden)[^>]*>")
                .containsPattern("id=\"application-tharindu-rajapaksha\"[^>]*hidden")
                .containsOnlyOnce("aria-current=\"true\"");
    }

    @Test
    void approveIsDisabledOnlyWhileADocumentFails() throws Exception {
        assertThat(approveButton("nimal-silva")).contains("disabled");
        assertThat(approveButton("malini-wijesekara")).contains("disabled");
        assertThat(approveButton("tharindu-rajapaksha")).doesNotContain("disabled");
        assertThat(approveButton("kasun-abeywardena")).doesNotContain("disabled");
    }

    private String approveButton(String id) throws Exception {
        String html = render();
        String detail = html.substring(html.indexOf("id=\"application-" + id + "\""));
        String button = detail.substring(detail.indexOf("review-button--approve"));
        return button.substring(0, button.indexOf('>'));
    }

    private String render() throws Exception {
        return mockMvc.perform(get("/admin/drivers/verification"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/driver-verification"))
                .andReturn().getResponse().getContentAsString();
    }
}
