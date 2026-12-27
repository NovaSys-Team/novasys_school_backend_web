package com.novasys.school.controller.web.admin;

import com.novasys.school.support.dto.AdminSupport;
import com.novasys.school.support.dto.AdminTicket;
import com.novasys.school.support.entity.enums.SenderRole;
import com.novasys.school.support.entity.enums.ServiceType;
import com.novasys.school.support.entity.enums.TicketKind;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.entity.enums.TicketStatus;
import com.novasys.school.support.service.AdminSupportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** The admin support pages: who may open them, what they render, and the two forms. */
@SpringBootTest
class AdminSupportControllerTests {

    private static final LocalDateTime OPENED = LocalDateTime.of(2026, 10, 19, 7, 14);

    @Autowired private WebApplicationContext context;
    @MockitoBean private AdminSupportService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void signedOutRedirectsToSignIn() throws Exception {
        mockMvc.perform(get("/admin/support"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/sign-in"));

        mockMvc.perform(get("/admin/support/1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/sign-in"));
    }

    @Test
    void adminSeesEveryTicketInsideTheSharedLayoutWithAnEnabledSidebarItem() throws Exception {
        when(service.list(null, null)).thenReturn(new AdminSupport(null, null, List.of(
                row(1L, "T-0001", TicketRaiser.PARENT, "Nimal Perera", TicketStatus.PENDING),
                row(2L, "DS-0002", TicketRaiser.DRIVER, "Ruwan Jayasinghe", TicketStatus.RESOLVED)), 4));
        when(service.countOpen()).thenReturn(4L);

        String html = mockMvc.perform(get("/admin/support").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/support"))
                .andExpect(model().attribute("activePage", "support"))
                .andReturn().getResponse().getContentAsString();

        assertThat(html).containsOnlyOnce("<main")
                .contains("T-0001", "DS-0002", "Nimal Perera", "Ruwan Jayasinghe", "Bus was late",
                        "19 Oct 07:14", "4 open · 2 shown",
                        "Complaints and service requests from parents and drivers",
                        "/admin/support/1", "/admin/support/2")
                // The sidebar item is now a real link, with the real open count on it.
                .containsPattern("nav-item\\s+is-active\" data-page=\"support\" href=\"/admin/support\"")
                .containsPattern("nav-badge\">\\s*4\\s*</span>");
    }

    @Test
    void theSidebarBadgeIsHiddenWhenNothingIsOpen() throws Exception {
        when(service.list(null, null)).thenReturn(new AdminSupport(null, null, List.of(), 0));
        when(service.countOpen()).thenReturn(0L);

        String html = mockMvc.perform(get("/admin/support").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(html).contains("No tickets match this filter.")
                .doesNotContain("nav-badge\">");
    }

    @Test
    void theFiltersAreHandedToTheServiceAndKeptOnTheForm() throws Exception {
        when(service.list(TicketStatus.PENDING, TicketRaiser.DRIVER))
                .thenReturn(new AdminSupport(TicketStatus.PENDING, TicketRaiser.DRIVER, List.of(), 1));

        String html = mockMvc.perform(get("/admin/support").with(user("admin").roles("ADMIN"))
                        .param("status", "PENDING").param("role", "DRIVER"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        verify(service).list(TicketStatus.PENDING, TicketRaiser.DRIVER);
        assertThat(html).contains("<option value=\"PENDING\" selected=\"selected\">PENDING</option>",
                "<option value=\"DRIVER\" selected=\"selected\">DRIVER</option>");
    }

    @Test
    void oneTicketShowsItsWholeTimelineAndBothForms() throws Exception {
        when(service.get(7L)).thenReturn(ticket());

        String html = mockMvc.perform(get("/admin/support/7").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/support-ticket"))
                .andExpect(model().attribute("activePage", "support"))
                .andReturn().getResponse().getContentAsString();

        assertThat(html).containsOnlyOnce("<main")
                .contains("T-0007 · Pickup time change", "Nimal Perera (PARENT)",
                        "nimal@example.com", "SERVICE_REQUEST", "Sanuli", "TIME",
                        "late-slip.jpg", "Reason: School starts later now.",
                        "Submitted successfully. Awaiting admin review.",
                        "We are checking with the driver now.", "NovaSys", "Test ADMIN",
                        "/admin/support/7/reply", "/admin/support/7/status", "name=\"_csrf\"");
    }

    @Test
    void replyingNeedsAdminAndCsrfAndComesBackToTheTicket() throws Exception {
        String path = "/admin/support/7/reply";

        mockMvc.perform(post(path).with(user("parent").roles("PARENT")).with(csrf())
                        .param("text", "hello")).andExpect(status().isForbidden());
        mockMvc.perform(post(path).with(user("admin").roles("ADMIN"))
                        .param("text", "hello")).andExpect(status().isForbidden());

        mockMvc.perform(post(path).with(user("admin@example.com").roles("ADMIN")).with(csrf())
                        .param("text", "On it."))
                .andExpect(redirectedUrl("/admin/support/7"));
        verify(service).reply(7L, "admin@example.com", "On it.");
    }

    @Test
    void anEmptyReplyIsSentBackToTheFormInsteadOfBeingSaved() throws Exception {
        mockMvc.perform(post("/admin/support/7/reply").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("text", "   "))
                .andExpect(redirectedUrl("/admin/support/7?error=Write+a+reply+first"));
        verify(service, never()).reply(any(Long.class), any(), any());
    }

    @Test
    void changingTheStatusNeedsAdminAndCsrfAndComesBackToTheTicket() throws Exception {
        String path = "/admin/support/7/status";

        mockMvc.perform(post(path).with(user("admin").roles("ADMIN"))
                        .param("status", "RESOLVED")).andExpect(status().isForbidden());

        mockMvc.perform(post(path).with(user("admin@example.com").roles("ADMIN")).with(csrf())
                        .param("status", "RESOLVED").param("note", "Driver spoken to."))
                .andExpect(redirectedUrl("/admin/support/7"));
        verify(service).changeStatus(eq(7L), eq(TicketStatus.RESOLVED), eq("admin@example.com"),
                eq("Driver spoken to."));
    }

    // ---------- fixtures ----------

    private AdminSupport.Row row(Long id, String ticketNo, TicketRaiser raisedByRole, String name,
                                 TicketStatus status) {
        return new AdminSupport.Row(id, ticketNo, raisedByRole, name, TicketKind.COMPLAINT,
                "DRIVER", "Bus was late", status, OPENED);
    }

    private AdminTicket ticket() {
        return new AdminTicket(7L, "T-0007", TicketRaiser.PARENT, "Nimal Perera", "nimal@example.com",
                TicketKind.SERVICE_REQUEST, "PICKUP", "Sanuli", ServiceType.TIME,
                "School starts later now.", "Pickup time change",
                "Please move the morning pickup fifteen minutes later.", null, "late-slip.jpg",
                TicketStatus.PENDING, OPENED, List.of(
                        new AdminTicket.Message(SenderRole.SYSTEM, "NovaSys",
                                "Submitted successfully. Awaiting admin review.",
                                TicketStatus.PENDING, OPENED),
                        new AdminTicket.Message(SenderRole.ADMIN, "Test ADMIN",
                                "We are checking with the driver now.", null, OPENED.plusHours(1))));
    }
}
