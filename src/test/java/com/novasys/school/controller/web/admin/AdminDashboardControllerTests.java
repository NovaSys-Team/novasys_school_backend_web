package com.novasys.school.controller.web.admin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminDashboardController.class)
class AdminDashboardControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void overviewContentIsRenderedOnceInsideTheLayout() throws Exception {
        String html = mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"))
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .containsOnlyOnce("<main")
                .containsOnlyOnce("Morning trips right now")
                .containsOnlyOnce("class=\"admin-sidebar\"")
                .contains("Good morning, Shehani", "Kumari Wickramasinghe");
    }

    @Test
    void everyIconHasAShape() throws Exception {
        String html = mockMvc.perform(get("/admin/dashboard"))
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("class=\"line-icon\"")
                .doesNotContainPattern("<svg[^>]*class=\"line-icon\"[^>]*>\\s*</svg>");
    }
}
