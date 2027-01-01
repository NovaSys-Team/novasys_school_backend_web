package com.novasys.school.controller.web.admin;

import com.novasys.school.payment.dto.AdminPaymentOverview;
import com.novasys.school.payment.dto.AdminPayments;
import com.novasys.school.payment.dto.InvoiceGenerationResult;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.SettlementStatus;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.service.AdminInvoiceGenerationService;
import com.novasys.school.payment.service.AdminPaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class AdminPaymentsControllerTests {
    @Autowired private WebApplicationContext context;
    @MockitoBean private AdminPaymentService service;
    @MockitoBean private AdminInvoiceGenerationService invoiceGeneration;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void signedOutRedirectsToSignIn() throws Exception {
        mockMvc.perform(get("/admin/payments"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/sign-in"));
    }

    @Test
    void adminGetsTheCurrentMonthInsideTheSharedLayout() throws Exception {
        YearMonth month = YearMonth.now();
        when(service.getOverview(month)).thenReturn(overview(month, 0));
        String html = mockMvc.perform(get("/admin/payments").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(view().name("admin/payments"))
                .andExpect(model().attribute("activePage", "payments"))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).containsOnlyOnce("<main").containsOnlyOnce("DEMO GATEWAY · no real money")
                .contains("Parent invoices", "Driver settlements", "Parents pay NovaSys · NovaSys settles drivers monthly")
                .containsPattern("nav-item\\s+is-active\" data-page=\"payments\" href=\"/admin/payments\"");
    }

    @Test
    void rendersFilteredInvoiceAndDraftWithCsrfToken() throws Exception {
        YearMonth month = YearMonth.of(2026, 10);
        when(service.getOverview(month)).thenReturn(overview(month, 0));
        when(service.listInvoices(month, InvoiceStatus.OVERDUE, "Perera")).thenReturn(List.of(
                new AdminPayments.Invoice(1L, "INV-10", "Perera", "Sanuli, Kavin", "Ruwan",
                        new BigDecimal("17000"), month.atDay(22), InvoiceStatus.OVERDUE, null)));
        when(service.listSettlements(month)).thenReturn(List.of(
                settlement(month, "PO-1", SettlementStatus.DRAFT),
                settlement(month, "PO-2", SettlementStatus.FAILED)));
        String html = mockMvc.perform(get("/admin/payments").with(user("admin").roles("ADMIN"))
                        .param("month", "2026-10").param("status", "OVERDUE").param("query", "Perera"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Invoiced · October", "To settle 5 Nov", "Sanuli, Kavin", "LKR 17,000.00",
                        "22 Oct", "Send reminder", "Call parent", "October 2026", "PAYOUT FAILED",
                        "/admin/payments/settlements/PO-1/approve", "name=\"_csrf\"")
                .containsOnlyOnce(">Approve<").doesNotContain("PO-2/approve");
    }

    @Test
    void approvalRequiresAdminAndCsrfAndRedirects() throws Exception {
        String path = "/admin/payments/settlements/PO-1/approve";
        mockMvc.perform(post(path).with(user("parent").roles("PARENT")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path).with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        mockMvc.perform(post(path).with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/payments"));
        verify(service).approveSettlement("PO-1");
    }

    // ---------- feature 1: generate invoices ----------

    @Test
    void theGenerateButtonNamesTheMonthItWillUse() throws Exception {
        YearMonth month = YearMonth.of(2026, 10);
        when(service.getOverview(month)).thenReturn(overview(month, 0));
        String html = mockMvc.perform(get("/admin/payments").with(user("admin").roles("ADMIN"))
                        .param("month", "2026-10"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Generate October 2026 invoices", "/admin/payments/invoices/generate");
    }

    @Test
    void generatingRequiresAdminAndCsrfAndReportsTheCounts() throws Exception {
        String path = "/admin/payments/invoices/generate";
        YearMonth month = YearMonth.of(2026, 10);
        when(invoiceGeneration.generateForMonth(month))
                .thenReturn(new InvoiceGenerationResult(month, 3, 2, 1));

        mockMvc.perform(post(path).param("month", "2026-10").with(user("parent").roles("PARENT")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path).param("month", "2026-10").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path).param("month", "2026-10").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/payments?month=2026-10"))
                .andExpect(flash().attribute("generationResult",
                        new InvoiceGenerationResult(month, 3, 2, 1)));
        verify(invoiceGeneration).generateForMonth(month);
    }

    @Test
    void aMonthTooFarAheadIsRefused() throws Exception {
        when(invoiceGeneration.generateForMonth(any()))
                .thenThrow(new PaymentException("That billing month is too far in the future.",
                        HttpStatus.BAD_REQUEST));
        mockMvc.perform(post("/admin/payments/invoices/generate").param("month", "2099-01")
                        .with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    // ---------- feature 2: reminders ----------

    @Test
    void sendingAReminderRequiresAdminAndCsrfAndPassesTheSignedInAdmin() throws Exception {
        String path = "/admin/payments/invoices/7/reminder";
        mockMvc.perform(post(path).param("month", "2026-10").with(user("parent").roles("PARENT")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path).param("month", "2026-10").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path).param("month", "2026-10")
                        .with(user("admin@novasys.lk").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/payments?month=2026-10"));
        // The admin's identity comes from the session, never from the request body.
        verify(service).sendReminder(7L, "admin@novasys.lk");
    }

    @Test
    void anAlreadyRemindedInvoiceShowsWhenAndOffersNoButton() throws Exception {
        YearMonth month = YearMonth.now();
        when(service.getOverview(month)).thenReturn(overview(month, 4));
        when(service.listInvoices(month, null, null)).thenReturn(List.of(
                new AdminPayments.Invoice(1L, "INV-10", "Perera", "Sanuli", "Ruwan",
                        new BigDecimal("17000"), month.atDay(22), InvoiceStatus.OVERDUE,
                        LocalDateTime.now().withHour(9).withMinute(5))));
        String html = mockMvc.perform(get("/admin/payments").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("4 reminders sent", "09:05", "Reminded today")
                .doesNotContain("/admin/payments/invoices/1/reminder");
    }

    @Test
    void aPaidInvoiceIsNeverOfferedAReminder() throws Exception {
        YearMonth month = YearMonth.now();
        when(service.getOverview(month)).thenReturn(overview(month, 0));
        when(service.listInvoices(month, null, null)).thenReturn(List.of(
                new AdminPayments.Invoice(1L, "INV-10", "Perera", "Sanuli", "Ruwan",
                        new BigDecimal("17000"), month.atDay(22), InvoiceStatus.PAID, null)));
        String html = mockMvc.perform(get("/admin/payments").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Not reminded", "Receipt").doesNotContain("Send reminder");
    }

    @Test
    void aCountOfOneReadsAsSingularAndEveryOtherCountAsPlural() throws Exception {
        YearMonth month = YearMonth.now();
        when(service.getOverview(month)).thenReturn(new AdminPaymentOverview(
                BigDecimal.ZERO, 1, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, 1, 1, BigDecimal.ZERO, 1, month.plusMonths(1).atDay(5)));
        String singular = mockMvc.perform(get("/admin/payments").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(singular).contains("1 invoice ·", "1 reminder sent", "1 driver ·")
                .doesNotContain("1 invoices", "1 reminders", "1 drivers");

        when(service.getOverview(month)).thenReturn(new AdminPaymentOverview(
                BigDecimal.ZERO, 2, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, 0, 2, BigDecimal.ZERO, 2, month.plusMonths(1).atDay(5)));
        String plural = mockMvc.perform(get("/admin/payments").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // Zero is plural too: "0 invoices", not "0 invoice".
        assertThat(plural).contains("2 invoices", "2 reminders sent", "2 drivers", "0 invoices ·");
    }

    private AdminPaymentOverview overview(YearMonth month, long remindersSent) {
        return new AdminPaymentOverview(BigDecimal.ZERO, 0, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, 0, remindersSent, BigDecimal.ZERO, 0, month.plusMonths(1).atDay(5));
    }

    private AdminPayments.Settlement settlement(YearMonth month, String code, SettlementStatus status) {
        return new AdminPayments.Settlement("Ruwan", code, month.atDay(1), BigDecimal.TEN,
                BigDecimal.valueOf(5), new BigDecimal("0.50"), new BigDecimal("9.50"), status);
    }
}
