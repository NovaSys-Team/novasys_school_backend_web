package com.novasys.school.controller.web.admin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminStudentsController.class)
class AdminStudentsControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void pageIsRenderedOnceInsideTheLayoutWithItsSidebarLinkActive() throws Exception {
        assertThat(render())
                .containsOnlyOnce("<main")
                .containsOnlyOnce("class=\"admin-sidebar\"")
                .containsOnlyOnce("636 students · 618 with a vehicle · 18 waiting")
                .containsPattern("<a class=\"nav-item\\s+is-active\" data-page=\"students-vehicles\" href=\"/admin/students\">");
    }

    @Test
    void everyStudentIsListedWithTheirVehicle() throws Exception {
        assertThat(render().split("class=\"student-row\"")).hasSize(7);
        assertThat(row("Sanuli Perera")).contains("Grade 5", "Visakha", "WP PH-4521", "Ruwan J.", "Paid", "At school");
        assertThat(row("Hiruni Bandara")).contains("WP CAB-1190", "Dilshan F.", "Due", "On the bus");
    }

    @Test
    void aStudentWithoutAVehicleShowsThePendingRequest() throws Exception {
        assertThat(row("Nethmi Fernando")).contains("No vehicle", "Request pending · Kumari W.", "Not riding");
    }

    @Test
    void schoolFilterListsEachSchoolOnce() throws Exception {
        assertThat(render())
                .containsOnlyOnce("<option value=\"\">All schools</option>")
                .containsOnlyOnce("<option value=\"Visakha\">")
                .containsOnlyOnce("<option value=\"Royal\">")
                .containsOnlyOnce("Export list");
    }

    @Test
    void rowsCarryTheValuesTheFiltersUse() throws Exception {
        assertThat(rowTag("Thisal Gunawardena")).contains("Chathura Gunawardena WP PH-4521",
                "data-school=\"Royal\"", "data-fees-due=\"true\"", "data-assigned=\"true\"");
        assertThat(rowTag("Sanuli Perera")).contains("data-fees-due=\"false\"");
        assertThat(rowTag("Nethmi Fernando")).contains("data-fees-due=\"false\"", "data-assigned=\"false\"");
    }

    @Test
    void onlyTheFirstStudentIsShownInitially() throws Exception {
        assertThat(render())
                .containsPattern("id=\"student-sanuli-perera\"(?![^>]*hidden)[^>]*>")
                .containsPattern("id=\"student-kavin-perera\"[^>]*hidden")
                .containsOnlyOnce("aria-current=\"true\"");
    }

    @Test
    void detailShowsTheVehicleAndHealthNote() throws Exception {
        assertThat(detail("sanuli-perera")).contains("WP PH-4521 · Toyota HiAce", "Ruwan J. · both trips",
                "Nadeesha Perera", "Peanut allergy", "Change vehicle", "Track");
        assertThat(detail("kavin-perera")).contains("None").doesNotContain("tone-text--danger");
    }

    @Test
    void aStudentWithoutAVehicleCanBeAssignedOneButNotTracked() throws Exception {
        assertThat(detail("nethmi-fernando")).contains("No vehicle", "Assign vehicle")
                .doesNotContain("Track", "both trips", "null");
    }

    private String detail(String id) throws Exception {
        String html = render();
        String detail = html.substring(html.indexOf("id=\"student-" + id + "\""));
        return detail.substring(0, detail.indexOf("</section>"));
    }

    private String rowTag(String name) throws Exception {
        String html = render();
        String tag = html.substring(html.indexOf("data-search=\"" + name));
        return tag.substring(0, tag.indexOf(">"));
    }

    private String row(String name) throws Exception {
        String html = render();
        String row = html.substring(html.indexOf(">" + name + "<"));
        return row.substring(0, row.indexOf("</tr>"));
    }

    private String render() throws Exception {
        return mockMvc.perform(get("/admin/students"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/students"))
                .andReturn().getResponse().getContentAsString();
    }
}
