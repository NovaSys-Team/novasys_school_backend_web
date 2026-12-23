package com.novasys.school.payment.service;

import com.novasys.school.payment.dto.InvoiceResponse;
import com.novasys.school.payment.dto.PaymentResponse;
import com.novasys.school.payment.dto.PaymentSummaryResponse;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.PaymentStatus;
import com.novasys.school.payment.repository.PaymentInvoiceRepository;
import com.novasys.school.payment.repository.PaymentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Read-only queries behind the parent's payment screens.
 *
 * <p>Every method takes the parent id from the verified token, so a parent can
 * only ever read their own payment information.
 */
@Service
public class ParentPaymentQueryService {

    /** An invoice in any of these states still owes money. */
    private static final List<InvoiceStatus> UNPAID_STATUSES = List.of(
            InvoiceStatus.PENDING,
            InvoiceStatus.OVERDUE,
            InvoiceStatus.PARTIAL,
            InvoiceStatus.FAILED);

    private static final int MONEY_SCALE = 2;

    private final PaymentInvoiceRepository paymentInvoiceRepository;
    private final PaymentRepository paymentRepository;

    public ParentPaymentQueryService(PaymentInvoiceRepository paymentInvoiceRepository,
                                     PaymentRepository paymentRepository) {
        this.paymentInvoiceRepository = paymentInvoiceRepository;
        this.paymentRepository = paymentRepository;
    }

    /** Total still owed, the invoice to pay next, and when it falls due. */
    @Transactional(readOnly = true)
    public PaymentSummaryResponse getSummary(Long parentId) {
        // Ordered by due date, so the first one is the one to pay next.
        List<PaymentInvoice> unpaid = paymentInvoiceRepository
                .findByParentIdAndStatusInOrderByDueDateAsc(parentId, UNPAID_STATUSES);

        BigDecimal outstanding = unpaid.stream()
                .map(invoice -> invoice.getTotalAmount().subtract(invoice.getAmountPaid()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        PaymentInvoice current = unpaid.isEmpty() ? null : unpaid.getFirst();

        return PaymentSummaryResponse.from(outstanding, current);
    }

    /** Every invoice of this parent, newest billing month first. */
    @Transactional(readOnly = true)
    public List<InvoiceResponse> getInvoices(Long parentId) {
        return paymentInvoiceRepository.findByParentIdOrderByBillingMonthDesc(parentId).stream()
                .map(InvoiceResponse::from)
                .toList();
    }

    /** Confirmed payments only, newest first. Failed attempts are not history. */
    @Transactional(readOnly = true)
    public List<PaymentResponse> getHistory(Long parentId) {
        return paymentRepository
                .findByParentIdAndStatusOrderByPaidAtDesc(parentId, PaymentStatus.CONFIRMED).stream()
                .map(PaymentResponse::from)
                .toList();
    }
}
