package com.novasys.school.payment.service;

import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.dto.FeeBreakdown;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.PaymentInvoiceLine;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.TripOption;
import com.novasys.school.payment.exception.NoBillableTransportException;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.PaymentInvoiceRepository;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Builds a parent's monthly invoice.
 *
 * <p>One invoice per parent per billing month, with one line per child, exactly
 * as the parent app shows it:
 *
 * <pre>
 * Invoice INV-2026-10-0418      Due 22 Oct
 * October 2026 total            LKR 17,000.00
 *   Sanuli . Ruwan J. . both trips   8,500.00
 *   Kavin  . Ruwan J. . both trips   8,500.00
 * </pre>
 *
 * <p>Every amount is calculated on the server. Nothing is ever read from a
 * request body.
 */
@Service
public class InvoiceService {

    /** Invoices fall due on the 22nd of the month being billed. */
    static final int DUE_DAY_OF_MONTH = 22;

    /** Money is stored as DECIMAL(12,2). */
    private static final int MONEY_SCALE = 2;

    private final PaymentInvoiceRepository paymentInvoiceRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final FeeCalculationService feeCalculationService;

    public InvoiceService(PaymentInvoiceRepository paymentInvoiceRepository,
                          StudentRepository studentRepository,
                          UserRepository userRepository,
                          FeeCalculationService feeCalculationService) {
        this.paymentInvoiceRepository = paymentInvoiceRepository;
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
        this.feeCalculationService = feeCalculationService;
    }

    /**
     * Creates this parent's invoice for one billing month, or returns the
     * invoice that already exists.
     *
     * Missing transport can be skipped by the caller in the same transaction.
     *
     * @throws PaymentException if the parent does not exist, or none of their
     *                          children has active transport
     */
    @Transactional(noRollbackFor = NoBillableTransportException.class)
    public PaymentInvoice createMonthlyInvoice(Long parentId, YearMonth billingMonth) {

        // STEP 1 - load the parent. A driver or admin id must not pass as a parent.
        User parent = userRepository.findById(parentId)
                .filter(user -> user.getRole() == Role.PARENT)
                .orElseThrow(() -> new PaymentException(
                        "Parent account not found.",
                        HttpStatus.NOT_FOUND));

        // STEP 2 - never bill the same parent twice for the same month.
        LocalDate monthStart = billingMonth.atDay(1);
        Optional<PaymentInvoice> existing =
                paymentInvoiceRepository.findByParentIdAndBillingMonth(parentId, monthStart);
        if (existing.isPresent()) {
            return existing.get();
        }

        // STEP 3 - the parent's children. This list includes children the parent
        //          has removed, so STEP 4 has to filter them out.
        List<Student> children = studentRepository.findByParentId(parentId);

        // STEP 4 - one line per child who is still on the service AND has a bus.
        List<PaymentInvoiceLine> lines = new ArrayList<>();
        for (Student child : children) {

            // A parent who removed a child must not be billed for that child
            // again. isOnService() treats a NULL active column as still on the
            // service, so children added before that column existed keep billing.
            if (!child.isOnService()) {
                continue;
            }

            FeeBreakdown breakdown;
            try {
                breakdown = feeCalculationService.calculateFor(child,
                        // TODO: read the real trip option from the transport assignment
                        //       once that module exists (Vishmi / Samani).
                        TripOption.BOTH_TRIPS);
            } catch (NoBillableTransportException notTransportedYet) {
                // This child has no active transport, or their driver has set no
                // price. Leave them off the invoice and carry on with the others.
                continue;
            }

            lines.add(PaymentInvoiceLine.builder()
                    .student(child)
                    .driver(breakdown.driver())
                    .tripOption(TripOption.BOTH_TRIPS)
                    .distanceKm(breakdown.distanceKm())
                    .ratePerKm(breakdown.ratePerKm())
                    .amount(breakdown.amount())
                    .build());
        }

        // STEP 5 - an invoice with no lines would be meaningless.
        if (lines.isEmpty()) {
            throw new NoBillableTransportException(
                    "This parent has no children with active transport.");
        }

        // STEP 6 - build the invoice and attach every line.
        BigDecimal totalAmount = lines.stream()
                .map(PaymentInvoiceLine::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        PaymentInvoice invoice = PaymentInvoice.builder()
                .invoiceNo(buildInvoiceNo(billingMonth, parentId))
                .parent(parent)
                .billingMonth(monthStart)
                .totalAmount(totalAmount)
                .amountPaid(BigDecimal.ZERO)
                .dueDate(monthStart.withDayOfMonth(DUE_DAY_OF_MONTH))
                .status(InvoiceStatus.PENDING)
                .build();

        lines.forEach(invoice::addLine);

        return paymentInvoiceRepository.save(invoice);
    }

    /** Builds the number the apps display, e.g. {@code INV-2026-10-0418}. */
    private static String buildInvoiceNo(YearMonth billingMonth, Long parentId) {
        return String.format("INV-%d-%02d-%04d",
                billingMonth.getYear(), billingMonth.getMonthValue(), parentId);
    }
}
