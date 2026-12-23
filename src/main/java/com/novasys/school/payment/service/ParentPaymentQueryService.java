package com.novasys.school.payment.service;

import com.novasys.school.payment.dto.InvoiceResponse;
import com.novasys.school.payment.dto.PaymentResponse;
import com.novasys.school.payment.dto.PaymentSummaryResponse;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.PaymentStatus;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.PaymentInvoiceRepository;
import com.novasys.school.payment.repository.PaymentRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/**
 * The queries behind the parent's payment screens.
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
    private final InvoiceService invoiceService;

    public ParentPaymentQueryService(PaymentInvoiceRepository paymentInvoiceRepository,
                                     PaymentRepository paymentRepository,
                                     InvoiceService invoiceService) {
        this.paymentInvoiceRepository = paymentInvoiceRepository;
        this.paymentRepository = paymentRepository;
        this.invoiceService = invoiceService;
    }

    /**
     * Total still owed, the invoice to pay next, and when it falls due.
     *
     * <p>This also builds this month's invoice if the parent has none yet, so
     * writing is allowed here and the method is not read-only.
     */
    @Transactional
    public PaymentSummaryResponse getSummary(Long parentId) {

        // TODO: invoice generation belongs in the Admin module or a monthly
        //       scheduled job. Creating it here keeps the parent app working
        //       until that exists.
        ensureInvoiceForThisMonth(parentId);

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

    /**
     * Builds this parent's invoice for the CURRENT month if they have none.
     *
     * <p>Only the current month, never a past or future one: back-dating a bill
     * a parent was never shown is not this method's business.
     */
    private void ensureInvoiceForThisMonth(Long parentId) {
        YearMonth thisMonth = YearMonth.now();
        LocalDate monthStart = thisMonth.atDay(1);

        if (paymentInvoiceRepository.findByParentIdAndBillingMonth(parentId, monthStart).isPresent()) {
            return;
        }

        try {
            invoiceService.createMonthlyInvoice(parentId, thisMonth);
        } catch (PaymentException nothingToBill) {
            // None of this parent's children has active transport yet, so there
            // is nothing to bill. That is not an error to put in front of a
            // parent: the summary is simply empty, which the app shows as
            // "No active transport subscription".
        } catch (DataIntegrityViolationException lostTheRace) {
            // Two summary requests can arrive together. The unique constraint
            // on (parent_id, billing_month) means one of them loses the race.
            // That is fine - the invoice exists, so read it again.
            Optional<PaymentInvoice> madeByTheOtherRequest =
                    paymentInvoiceRepository.findByParentIdAndBillingMonth(parentId, monthStart);

            if (madeByTheOtherRequest.isEmpty()) {
                // The clash was something else entirely, so do not hide it.
                throw lostTheRace;
            }
        }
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
