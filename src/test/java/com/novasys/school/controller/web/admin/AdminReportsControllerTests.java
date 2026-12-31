package com.novasys.school.controller.web.admin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminReportsController.class)
class AdminReportsControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void pageIsRenderedOnceInsideTheLayoutWithItsSidebarLinkActive() throws Exception {
        assertThat(render())
                .containsOnlyOnce("<main")
                .containsOnlyOnce("class=\"admin-sidebar\"")
                .containsOnlyOnce("Pick a report, set the dates and download")
                .doesNotContain("class=\"header-actions\"")
                .containsPattern("<a class=\"nav-item\\s+is-active\" data-page=\"reports\" href=\"/admin/reports\">");
    }

    @Test
    void everyReportTypeIsOfferedWithTheFirstChosen() throws Exception {
        String html = render();
        assertThat(html.split("class=\"report-card\"")).hasSize(7);
        assertThat(html)
                .contains("Attendance", "Trips &amp; on-time", "Payments", "Driver performance",
                        "Incidents &amp; SOS", "Students by vehicle")
                .containsPattern("name=\"report\" value=\"attendance\" checked")
                .containsOnlyOnce("name=\"report\" value=\"attendance\"");
        assertThat(html.split("name=\"report\" value=\"[^\"]+\" checked")).hasSize(2);
    }

    @Test
    void optionsStartWithTheSampleRangeAndPdf() throws Exception {
        assertThat(render())
                .contains("type=\"date\" id=\"report-from\" name=\"from\" value=\"2026-10-01\" max=\"2026-10-19\"")
                .contains("type=\"date\" id=\"report-to\" name=\"to\" value=\"2026-10-19\" min=\"2026-10-01\"")
                .containsOnlyOnce("<option value=\"\">All schools</option>")
                .containsOnlyOnce("<option value=\"Visakha\">")
                .containsPattern("name=\"format\" value=\"PDF\" checked")
                .containsOnlyOnce(">Generate PDF</button>");
    }

    @Test
    void recentReportsAreListed() throws Exception {
        String html = render();
        String body = html.substring(html.indexOf("<tbody>"), html.indexOf("</tbody>"));
        assertThat(body.split("<tr>")).hasSize(4);
        assertThat(body).contains("Sep 2026", "1 Oct · Shehani K.", "Term 3", "28 Sep · Kavindu H.",
                "aria-label=\"Download Incidents &amp; SOS, Term 3\"");
    }

    @Test
    void everyIconHasAShape() throws Exception {
        assertThat(render()).doesNotContainPattern("<svg[^>]*class=\"line-icon\"[^>]*>\\s*</svg>");
    }

    private String render() throws Exception {
        return mockMvc.perform(get("/admin/reports"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/reports"))
                .andReturn().getResponse().getContentAsString();
    }
}
