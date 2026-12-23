package com.novasys.school.payment.service;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.dto.PaymentSummaryResponse;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.PaymentInvoiceRepository;
import com.novasys.school.payment.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The parent's summary screen, including the invoice it builds on the way.
 *
 * <p>Nothing else in the system creates a parent's monthly invoice yet, so the
 * summary does it. These tests pin down that it happens exactly once and that a
 * parent with no transport is never shown an error for it.
 */
class ParentPaymentQueryServiceTests {

    private static final Long PARENT_ID = 7L;
    private static final YearMonth THIS_MONTH = YearMonth.now();
    private static final LocalDate MONTH_START = THIS_MONTH.atDay(1);

    private static final List<InvoiceStatus> UNPAID = List.of(
            InvoiceStatus.PENDING,
            InvoiceStatus.OVERDUE,
            InvoiceStatus.PARTIAL,
            InvoiceStatus.FAILED);

    private final PaymentInvoiceRepository paymentInvoiceRepository =
            mock(PaymentInvoiceRepository.class);
    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final InvoiceService invoiceService = mock(InvoiceService.class);

    private final ParentPaymentQueryService service = new ParentPaymentQueryService(
            paymentInvoiceRepository, paymentRepository, invoiceService);

    @Test
    void aParentWithChildrenGetsThisMonthsInvoiceBuiltOnTheirFirstSummary() {
        PaymentInvoice invoice = invoice("17000.00", "0.00");

        // Nothing billed yet this month.
        when(paymentInvoiceRepository.findByParentIdAndBillingMonth(PARENT_ID, MONTH_START))
                .thenReturn(Optional.empty());
        when(invoiceService.createMonthlyInvoice(PARENT_ID, THIS_MONTH)).thenReturn(invoice);
        when(paymentInvoiceRepository.findByParentIdAndStatusInOrderByDueDateAsc(PARENT_ID, UNPAID))
                .thenReturn(List.of(invoice));

        PaymentSummaryResponse summary = service.getSummary(PARENT_ID);

        verify(invoiceService).createMonthlyInvoice(PARENT_ID, THIS_MONTH);
        assertThat(summary.outstanding()).isEqualByComparingTo("17000.00");
        assertThat(summary.currentInvoice()).isNotNull();
        assertThat(summary.currentInvoice().invoiceNo()).isEqualTo("INV-TEST-0007");
        assertThat(summary.nearestDueDate()).isEqualTo(invoice.getDueDate());
    }

    @Test
    void aSecondSummaryDoesNotBuildASecondInvoice() {
        PaymentInvoice invoice = invoice("17000.00", "0.00");

        // Missing the first time, there the second time - exactly what happens
        // once the first call has created it.
        when(paymentInvoiceRepository.findByParentIdAndBillingMonth(PARENT_ID, MONTH_START))
                .thenReturn(Optional.empty(), Optional.of(invoice));
        when(invoiceService.createMonthlyInvoice(PARENT_ID, THIS_MONTH)).thenReturn(invoice);
        when(paymentInvoiceRepository.findByParentIdAndStatusInOrderByDueDateAsc(PARENT_ID, UNPAID))
                .thenReturn(List.of(invoice));

        service.getSummary(PARENT_ID);
        PaymentSummaryResponse second = service.getSummary(PARENT_ID);

        verify(invoiceService, times(1)).createMonthlyInvoice(PARENT_ID, THIS_MONTH);
        assertThat(second.outstanding()).isEqualByComparingTo("17000.00");
    }

    @Test
    void aParentWithNoTransportGetsAnEmptySummaryAndNoError() {
        when(paymentInvoiceRepository.findByParentIdAndBillingMonth(PARENT_ID, MONTH_START))
                .thenReturn(Optional.empty());
        when(invoiceService.createMonthlyInvoice(PARENT_ID, THIS_MONTH))
                .thenThrow(new PaymentException(
                        "This parent has no children with active transport.",
                        HttpStatus.UNPROCESSABLE_CONTENT));
        when(paymentInvoiceRepository.findByParentIdAndStatusInOrderByDueDateAsc(PARENT_ID, UNPAID))
                .thenReturn(List.of());

        // The refusal must never reach the parent: this is the app's
        // "No active transport subscription" state, not a failure.
        PaymentSummaryResponse summary = service.getSummary(PARENT_ID);

        assertThat(summary.outstanding()).isEqualByComparingTo("0.00");
        assertThat(summary.currentInvoice()).isNull();
        assertThat(summary.nearestDueDate()).isNull();
    }

    @Test
    void losingTheRaceToBuildTheInvoiceIsNotAnErrorTheParentSees() {
        PaymentInvoice builtByTheOtherRequest = invoice("17000.00", "0.00");

        // Missing when this request looks, there when it looks again: another
        // request created it in between and won the unique constraint.
        when(paymentInvoiceRepository.findByParentIdAndBillingMonth(PARENT_ID, MONTH_START))
                .thenReturn(Optional.empty(), Optional.of(builtByTheOtherRequest));
        when(invoiceService.createMonthlyInvoice(PARENT_ID, THIS_MONTH))
                .thenThrow(new DataIntegrityViolationException(
                        "duplicate key value violates unique constraint "
                                + "\"uk_payment_invoices_parent_month\""));
        when(paymentInvoiceRepository.findByParentIdAndStatusInOrderByDueDateAsc(PARENT_ID, UNPAID))
                .thenReturn(List.of(builtByTheOtherRequest));

        // No 500: the summary still comes back, built on the invoice the other
        // request created.
        PaymentSummaryResponse summary = service.getSummary(PARENT_ID);

        assertThat(summary.outstanding()).isEqualByComparingTo("17000.00");
        assertThat(summary.currentInvoice()).isNotNull();
        assertThat(summary.currentInvoice().invoiceNo()).isEqualTo("INV-TEST-0007");

        // It looked again rather than trusting that the insert had worked.
        verify(paymentInvoiceRepository, times(2))
                .findByParentIdAndBillingMonth(PARENT_ID, MONTH_START);
    }

    @Test
    void aClashThatIsNotTheLostRaceIsStillReported() {
        // Still no invoice on the second look, so the clash was something else
        // and hiding it would hide a real fault.
        when(paymentInvoiceRepository.findByParentIdAndBillingMonth(PARENT_ID, MONTH_START))
                .thenReturn(Optional.empty());
        when(invoiceService.createMonthlyInvoice(PARENT_ID, THIS_MONTH))
                .thenThrow(new DataIntegrityViolationException("some other constraint"));

        assertThatThrownBy(() -> service.getSummary(PARENT_ID))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("some other constraint");
    }

    @Test
    void onlyTheCurrentMonthIsEverBuiltHere() {
        when(paymentInvoiceRepository.findByParentIdAndBillingMonth(PARENT_ID, MONTH_START))
                .thenReturn(Optional.empty());
        when(invoiceService.createMonthlyInvoice(PARENT_ID, THIS_MONTH))
                .thenReturn(invoice("17000.00", "0.00"));
        when(paymentInvoiceRepository.findByParentIdAndStatusInOrderByDueDateAsc(PARENT_ID, UNPAID))
                .thenReturn(List.of());

        service.getSummary(PARENT_ID);

        // No back-dating and no billing ahead: a parent is never handed a bill
        // for a month they were not shown.
        verify(invoiceService, never()).createMonthlyInvoice(anyLong(), eq(THIS_MONTH.minusMonths(1)));
        verify(invoiceService, never()).createMonthlyInvoice(anyLong(), eq(THIS_MONTH.plusMonths(1)));
        verify(invoiceService, times(1)).createMonthlyInvoice(anyLong(), any(YearMonth.class));
    }

    @Test
    void whatIsStillOwedIsTheTotalMinusWhatHasAlreadyBeenPaid() {
        when(paymentInvoiceRepository.findByParentIdAndBillingMonth(PARENT_ID, MONTH_START))
                .thenReturn(Optional.of(invoice("17000.00", "0.00")));
        when(paymentInvoiceRepository.findByParentIdAndStatusInOrderByDueDateAsc(PARENT_ID, UNPAID))
                .thenReturn(List.of(invoice("17000.00", "5000.00")));

        PaymentSummaryResponse summary = service.getSummary(PARENT_ID);

        assertThat(summary.outstanding()).isEqualByComparingTo("12000.00");
        verify(invoiceService, never()).createMonthlyInvoice(anyLong(), any(YearMonth.class));
    }

    private static PaymentInvoice invoice(String total, String paid) {
        return PaymentInvoice.builder()
                .id(31L)
                .invoiceNo("INV-TEST-0007")
                .parent(User.builder()
                        .id(PARENT_ID)
                        .fullName("Amal Perera")
                        .role(Role.PARENT)
                        .build())
                .billingMonth(MONTH_START)
                .totalAmount(new BigDecimal(total))
                .amountPaid(new BigDecimal(paid))
                .dueDate(MONTH_START.withDayOfMonth(22))
                .status(InvoiceStatus.PENDING)
                .build();
    }
}
