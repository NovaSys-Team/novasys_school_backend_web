package com.novasys.school.payment.service;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.entity.Payment;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.PaymentMethod;
import com.novasys.school.payment.entity.enums.PaymentStatus;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.PaymentInvoiceRepository;
import com.novasys.school.payment.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTests {

    private static final Long PARENT_ID = 418L;
    private static final Long OTHER_PARENT_ID = 999L;
    private static final Long INVOICE_ID = 77L;
    private static final LocalDate MONTH_START = LocalDate.of(2026, 10, 1);

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final PaymentInvoiceRepository paymentInvoiceRepository = mock(PaymentInvoiceRepository.class);

    private final PaymentService service = new PaymentService(paymentRepository, paymentInvoiceRepository);

    // ---------- (a) successful payment ----------

    @Test
    void payingAnInvoiceConfirmsThePaymentAndMarksTheInvoicePaid() {
        PaymentInvoice invoice = pendingInvoice(PARENT_ID, "17000.00", "0.00");
        givenInvoiceIsLockedAndLoaded(invoice);
        givenNoConfirmedPaymentYet();
        givenSaveReturnsWhateverItIsGiven();

        Payment payment = service.payInvoice(PARENT_ID, INVOICE_ID, PaymentMethod.CARD, false);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(payment.getAmount()).isEqualByComparingTo("17000.00");
        assertThat(payment.getMethod()).isEqualTo(PaymentMethod.CARD);
        assertThat(payment.getPaidAt()).isNotNull();
        assertThat(payment.getFailureReason()).isNull();
        assertThat(payment.isSimulated()).isTrue();
        assertThat(payment.getReference()).startsWith("INV-2026-10-0418-");
        assertThat(payment.getReceiptNumber()).isEqualTo("R-" + payment.getReference());

        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
        assertThat(invoice.getAmountPaid()).isEqualByComparingTo(invoice.getTotalAmount());
        verify(paymentInvoiceRepository).save(invoice);
    }

    // ---------- (b) simulated failure ----------

    @Test
    void aSimulatedDeclineLeavesTheInvoiceUnpaid() {
        PaymentInvoice invoice = pendingInvoice(PARENT_ID, "17000.00", "0.00");
        givenInvoiceIsLockedAndLoaded(invoice);
        givenNoConfirmedPaymentYet();
        givenSaveReturnsWhateverItIsGiven();

        Payment payment = service.payInvoice(PARENT_ID, INVOICE_ID, PaymentMethod.BANK, true);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.getPaidAt()).isNull();
        assertThat(payment.getFailureReason()).isEqualTo("Simulated decline for testing.");
        assertThat(payment.isSimulated()).isTrue();

        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.FAILED);
        assertThat(invoice.getAmountPaid()).isEqualByComparingTo("0.00");
    }

    // ---------- (c) already paid ----------

    @Test
    void anInvoiceAlreadyMarkedPaidCannotBePaidAgain() {
        PaymentInvoice invoice = pendingInvoice(PARENT_ID, "17000.00", "17000.00");
        invoice.setStatus(InvoiceStatus.PAID);
        givenInvoiceIsLockedAndLoaded(invoice);

        assertThatThrownBy(() -> service.payInvoice(PARENT_ID, INVOICE_ID, PaymentMethod.CARD, false))
                .isInstanceOf(PaymentException.class)
                .hasMessage("This invoice has already been paid.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void anInvoiceWithAConfirmedPaymentAlreadyRecordedCannotBePaidAgain() {
        PaymentInvoice invoice = pendingInvoice(PARENT_ID, "17000.00", "0.00");
        givenInvoiceIsLockedAndLoaded(invoice);
        when(paymentRepository.existsByInvoiceIdAndStatus(INVOICE_ID, PaymentStatus.CONFIRMED))
                .thenReturn(true);

        assertThatThrownBy(() -> service.payInvoice(PARENT_ID, INVOICE_ID, PaymentMethod.CARD, false))
                .isInstanceOf(PaymentException.class)
                .hasMessage("This invoice has already been paid.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    // ---------- (d) another parent's invoice ----------

    @Test
    void anotherParentsInvoiceLooksExactlyLikeAMissingOne() {
        PaymentInvoice someoneElses = pendingInvoice(OTHER_PARENT_ID, "17000.00", "0.00");
        givenInvoiceIsLockedAndLoaded(someoneElses);

        assertThatThrownBy(() -> service.payInvoice(PARENT_ID, INVOICE_ID, PaymentMethod.CARD, false))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Invoice not found.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void anInvoiceThatDoesNotExistGivesTheSameAnswerAsSomeoneElsesInvoice() {
        when(paymentInvoiceRepository.findByIdForUpdate(INVOICE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.payInvoice(PARENT_ID, INVOICE_ID, PaymentMethod.CARD, false))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Invoice not found.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ---------- (e) the amount comes from the invoice ----------

    @Test
    void theAmountIsTheInvoiceBalanceAndCannotBeChosenByTheCaller() {
        // A part-paid invoice: 17,000 owed, 5,000 already received.
        PaymentInvoice invoice = pendingInvoice(PARENT_ID, "17000.00", "5000.00");
        invoice.setStatus(InvoiceStatus.PARTIAL);
        givenInvoiceIsLockedAndLoaded(invoice);
        givenNoConfirmedPaymentYet();
        givenSaveReturnsWhateverItIsGiven();

        Payment payment = service.payInvoice(PARENT_ID, INVOICE_ID, PaymentMethod.WALLET, false);

        // 17000.00 - 5000.00, taken from the invoice. The request carries no amount at all.
        assertThat(payment.getAmount()).isEqualByComparingTo("12000.00");
        assertThat(invoice.getAmountPaid()).isEqualByComparingTo("17000.00");
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
    }

    // ---------- (f) receipts ----------

    @Test
    void aReceiptBelongingToAnotherParentIsNotRevealed() {
        Payment someoneElses = confirmedPayment(OTHER_PARENT_ID);
        when(paymentRepository.findByReference("INV-2026-10-0999-123")).thenReturn(Optional.of(someoneElses));

        assertThatThrownBy(() -> service.findReceipt(PARENT_ID, "INV-2026-10-0999-123"))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Receipt not found.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void aParentCanReadTheirOwnConfirmedReceipt() {
        Payment mine = confirmedPayment(PARENT_ID);
        when(paymentRepository.findByReference("INV-2026-10-0418-123")).thenReturn(Optional.of(mine));

        assertThat(service.findReceipt(PARENT_ID, "INV-2026-10-0418-123")).isSameAs(mine);
    }

    @Test
    void aFailedPaymentHasNoReceipt() {
        Payment failed = confirmedPayment(PARENT_ID);
        failed.setStatus(PaymentStatus.FAILED);
        when(paymentRepository.findByReference("INV-2026-10-0418-123")).thenReturn(Optional.of(failed));

        assertThatThrownBy(() -> service.findReceipt(PARENT_ID, "INV-2026-10-0418-123"))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Receipt not found.");
    }

    // ---------- fixtures ----------

    private void givenInvoiceIsLockedAndLoaded(PaymentInvoice invoice) {
        when(paymentInvoiceRepository.findByIdForUpdate(INVOICE_ID)).thenReturn(Optional.of(invoice));
    }

    private void givenNoConfirmedPaymentYet() {
        when(paymentRepository.existsByInvoiceIdAndStatus(eq(INVOICE_ID), any(PaymentStatus.class)))
                .thenReturn(false);
    }

    private void givenSaveReturnsWhateverItIsGiven() {
        when(paymentRepository.save(any(Payment.class))).thenAnswer(call -> call.getArgument(0));
        when(paymentInvoiceRepository.save(any(PaymentInvoice.class))).thenAnswer(call -> call.getArgument(0));
    }

    private static PaymentInvoice pendingInvoice(Long ownerId, String total, String paid) {
        return PaymentInvoice.builder()
                .id(INVOICE_ID)
                .invoiceNo("INV-2026-10-0418")
                .parent(user(ownerId))
                .billingMonth(MONTH_START)
                .totalAmount(new BigDecimal(total))
                .amountPaid(new BigDecimal(paid))
                .dueDate(LocalDate.of(2026, 10, 22))
                .status(InvoiceStatus.PENDING)
                .build();
    }

    private static Payment confirmedPayment(Long ownerId) {
        return Payment.builder()
                .id(5L)
                .reference("INV-2026-10-0418-123")
                .receiptNumber("R-INV-2026-10-0418-123")
                .parent(user(ownerId))
                .method(PaymentMethod.CARD)
                .status(PaymentStatus.CONFIRMED)
                .amount(new BigDecimal("17000.00"))
                .paidAt(LocalDateTime.of(2026, 10, 20, 9, 30))
                .simulated(true)
                .build();
    }

    private static User user(Long id) {
        return User.builder()
                .id(id)
                .email("parent" + id + "@example.com")
                .fullName("Parent " + id)
                .role(Role.PARENT)
                .build();
    }
}
