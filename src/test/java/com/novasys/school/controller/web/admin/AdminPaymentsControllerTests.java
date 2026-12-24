package com.novasys.school.controller.web.admin;

import com.novasys.school.payment.dto.AdminPaymentOverview;
import com.novasys.school.payment.dto.AdminPayments;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.SettlementStatus;
import com.novasys.school.payment.service.AdminPaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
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
        when(service.getOverview(month)).thenReturn(overview(month));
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
        when(service.getOverview(month)).thenReturn(overview(month));
        when(service.listInvoices(month, InvoiceStatus.OVERDUE, "Perera")).thenReturn(List.of(
                new AdminPayments.Invoice(1L, "INV-10", "Perera", "Sanuli, Kavin", "Ruwan",
                        new BigDecimal("17000"), month.atDay(22), InvoiceStatus.OVERDUE)));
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

    private AdminPaymentOverview overview(YearMonth month) {
        return new AdminPaymentOverview(BigDecimal.ZERO, 0, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, 0, BigDecimal.ZERO, 0, month.plusMonths(1).atDay(5));
    }

    private AdminPayments.Settlement settlement(YearMonth month, String code, SettlementStatus status) {
        return new AdminPayments.Settlement("Ruwan", code, month.atDay(1), BigDecimal.TEN,
                BigDecimal.valueOf(5), new BigDecimal("0.50"), new BigDecimal("9.50"), status);
    }
}
