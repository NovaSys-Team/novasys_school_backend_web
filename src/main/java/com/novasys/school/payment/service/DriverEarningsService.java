package com.novasys.school.payment.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.payment.dto.DriverMonthSummaryResponse;
import com.novasys.school.payment.dto.DriverStudentPaymentResponse;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.PaymentInvoiceLine;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.StudentPaymentFilter;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.PaymentDriverRepository;
import com.novasys.school.payment.repository.PaymentInvoiceLineRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;

/**
 * What a driver has earned in a month, and the per-child detail behind it.
 *
 * <p>The caller's USER id comes from the verified token and is mapped to their
 * DRIVER profile here, so a driver can only ever see their own earnings.
 */
@Service
public class DriverEarningsService {

    /** NovaSys keeps a 5% service fee, as stated on the driver's pricing screen. */
    static final BigDecimal FEE_PERCENT = new BigDecimal("5.00");

    /** Settlements are paid on the 5th of the following month. */
    static final int SETTLEMENT_DAY = 5;

    static final String DRIVER_NOT_FOUND = "Driver profile not found.";

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final int MONEY_SCALE = 2;

    private final PaymentInvoiceLineRepository paymentInvoiceLineRepository;
    private final PaymentDriverRepository paymentDriverRepository;

    public DriverEarningsService(PaymentInvoiceLineRepository paymentInvoiceLineRepository,
                                 PaymentDriverRepository paymentDriverRepository) {
        this.paymentInvoiceLineRepository = paymentInvoiceLineRepository;
        this.paymentDriverRepository = paymentDriverRepository;
    }

    /** Earnings, fee and net for one month. */
    @Transactional(readOnly = true)
    public DriverMonthSummaryResponse getMonthSummary(Long userId, YearMonth month) {
        Driver driver = requireDriver(userId);
        LocalDate monthStart = month.atDay(1);

        List<PaymentInvoiceLine> lines =
                paymentInvoiceLineRepository.findForDriverMonth(driver.getId(), monthStart);

        // Earnings are ONLY money parents have actually paid. An unpaid
        // invoice never counts toward a settlement.
        BigDecimal grossEarnings = sumOf(lines.stream().filter(DriverEarningsService::isPaid).toList());
        BigDecimal unpaidAmount = sumOf(lines.stream().filter(line -> !isPaid(line)).toList());

        BigDecimal feeAmount = grossEarnings
                .multiply(FEE_PERCENT)
                .divide(ONE_HUNDRED, MONEY_SCALE, RoundingMode.HALF_UP);

        BigDecimal netAmount = grossEarnings.subtract(feeAmount);

        int paidCount = (int) lines.stream().filter(DriverEarningsService::isPaid).count();
        int unpaidCount = lines.size() - paidCount;

        return new DriverMonthSummaryResponse(
                month, grossEarnings, FEE_PERCENT, feeAmount, netAmount,
                paidCount, unpaidCount, unpaidAmount);
    }

    /**
     * One row per child the driver carries in that month, optionally narrowed by
     * a search term or a status.
     *
     * @param query  matched against the child's name OR the parent's name, case
     *               ignored. Blank or null means no search.
     * @param status keep only rows with this status. Null means all.
     */
    @Transactional(readOnly = true)
    public List<DriverStudentPaymentResponse> getStudents(Long userId, YearMonth month,
                                                          String query, StudentPaymentFilter status) {
        Driver driver = requireDriver(userId);
        LocalDate monthStart = month.atDay(1);

        // Fetches the child, the invoice and the parent in one query, so building
        // the rows below does not fire an extra query per child.
        List<PaymentInvoiceLine> lines =
                paymentInvoiceLineRepository.findForDriverMonthWithDetails(driver.getId(), monthStart);

        String search = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        return lines.stream()
                .map(DriverEarningsService::toRow)
                .filter(row -> search.isEmpty()
                        || row.studentName().toLowerCase(Locale.ROOT).contains(search)
                        || row.parentName().toLowerCase(Locale.ROOT).contains(search))
                .filter(row -> status == null || row.status() == status)
                .toList();
    }

    /** Maps one invoice line to the row the driver app shows. */
    private static DriverStudentPaymentResponse toRow(PaymentInvoiceLine line) {
        PaymentInvoice invoice = line.getInvoice();

        return new DriverStudentPaymentResponse(
                line.getId(),
                line.getStudent().getFullName(),
                invoice.getParent().getFullName(),
                line.getAmount(),
                line.getDistanceKm(),
                line.getTripOption(),
                invoice.getDueDate(),
                statusOf(invoice));
    }

    /** PAID when the invoice is paid, OVERDUE when it is past due, otherwise DUE. */
    private static StudentPaymentFilter statusOf(PaymentInvoice invoice) {
        return switch (invoice.getStatus()) {
            case PAID -> StudentPaymentFilter.PAID;
            case OVERDUE -> StudentPaymentFilter.OVERDUE;
            default -> StudentPaymentFilter.DUE;
        };
    }

    private static boolean isPaid(PaymentInvoiceLine line) {
        return line.getInvoice().getStatus() == InvoiceStatus.PAID;
    }

    private static BigDecimal sumOf(List<PaymentInvoiceLine> lines) {
        return lines.stream()
                .map(PaymentInvoiceLine::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Maps the caller's USER id to their DRIVER profile, the same way
     * {@link DriverAccountService} does. The JWT carries a user id, not a driver id.
     */
    private Driver requireDriver(Long userId) {
        return paymentDriverRepository.findByUserId(userId)
                .orElseThrow(() -> new PaymentException(DRIVER_NOT_FOUND, HttpStatus.NOT_FOUND));
    }
}
