package com.novasys.school.payment.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.payment.dto.DriverMonthSummaryResponse;
import com.novasys.school.payment.entity.DriverBankAccount;
import com.novasys.school.payment.entity.DriverSettlement;
import com.novasys.school.payment.entity.DriverSettlementLine;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.PaymentInvoiceLine;
import com.novasys.school.payment.entity.PaymentReminder;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.SettlementStatus;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.DriverBankAccountRepository;
import com.novasys.school.payment.repository.DriverSettlementLineRepository;
import com.novasys.school.payment.repository.DriverSettlementRepository;
import com.novasys.school.payment.repository.PaymentDriverRepository;
import com.novasys.school.payment.repository.PaymentInvoiceLineRepository;
import com.novasys.school.payment.repository.PaymentReminderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/**
 * Builds a driver's monthly payout, and records reminders sent to parents.
 *
 * <p>A settlement is a snapshot. Once it exists it is never recalculated, so a
 * payout an admin has already approved cannot change afterwards.
 */
@Service
public class SettlementService {

    static final String DRIVER_NOT_FOUND = "Driver profile not found.";
    static final String LINE_NOT_FOUND = "Student payment not found.";
    static final String ALREADY_PAID = "This invoice is already paid.";
    static final String REMINDER_ALREADY_SENT = "A reminder has already been sent.";

    private final DriverSettlementRepository driverSettlementRepository;
    private final DriverSettlementLineRepository driverSettlementLineRepository;
    private final DriverBankAccountRepository driverBankAccountRepository;
    private final PaymentInvoiceLineRepository paymentInvoiceLineRepository;
    private final PaymentReminderRepository paymentReminderRepository;
    private final PaymentDriverRepository paymentDriverRepository;
    private final DriverEarningsService driverEarningsService;

    public SettlementService(DriverSettlementRepository driverSettlementRepository,
                             DriverSettlementLineRepository driverSettlementLineRepository,
                             DriverBankAccountRepository driverBankAccountRepository,
                             PaymentInvoiceLineRepository paymentInvoiceLineRepository,
                             PaymentReminderRepository paymentReminderRepository,
                             PaymentDriverRepository paymentDriverRepository,
                             DriverEarningsService driverEarningsService) {
        this.driverSettlementRepository = driverSettlementRepository;
        this.driverSettlementLineRepository = driverSettlementLineRepository;
        this.driverBankAccountRepository = driverBankAccountRepository;
        this.paymentInvoiceLineRepository = paymentInvoiceLineRepository;
        this.paymentReminderRepository = paymentReminderRepository;
        this.paymentDriverRepository = paymentDriverRepository;
        this.driverEarningsService = driverEarningsService;
    }

    /**
     * The driver's settlement for one month.
     *
     * <p>A DRAFT is rebuilt from the current figures each time it is read. Any
     * other status is returned exactly as it is and is never recalculated.
     */
    @Transactional
    public DriverSettlement getOrCreateDraft(Long userId, YearMonth month) {
        Driver driver = requireDriver(userId);
        LocalDate monthStart = month.atDay(1);

        Optional<DriverSettlement> existing = driverSettlementRepository
                .findByDriverIdAndSettlementMonth(driver.getId(), monthStart);

        // A DRAFT is only a preview, so it is refreshed every time it is
        // read - otherwise a parent paying late would leave the driver
        // short. Once an admin approves it, the figures are frozen.
        if (existing.isPresent()) {
            DriverSettlement settlement = existing.get();

            if (settlement.getStatus() != SettlementStatus.DRAFT) {
                return settlement;
            }

            applyFigures(settlement, driverEarningsService.getMonthSummary(userId, month));

            // A DRAFT has not paid anybody yet, so it follows the driver's
            // current account. The early return above means a settlement that
            // has left DRAFT keeps the account it actually paid into.
            settlement.setBankAccount(activeAccountOf(driver));

            // Replace the old preview's lines with the paid lines as they stand now.
            driverSettlementLineRepository.deleteBySettlementId(settlement.getId());
            writeSettlementLines(settlement, driver.getId(), monthStart);

            return driverSettlementRepository.save(settlement);
        }

        DriverSettlement settlement = DriverSettlement.builder()
                .settlementCode(buildSettlementCode(month, driver.getId()))
                .driver(driver)
                .settlementMonth(monthStart)
                .settlementDate(month.plusMonths(1).atDay(DriverEarningsService.SETTLEMENT_DAY))
                .status(SettlementStatus.DRAFT)
                .bankAccount(activeAccountOf(driver))
                .build();

        applyFigures(settlement, driverEarningsService.getMonthSummary(userId, month));

        DriverSettlement saved = driverSettlementRepository.save(settlement);
        writeSettlementLines(saved, driver.getId(), monthStart);

        return saved;
    }

    /** The driver's current payout account, or null if they have not added one. */
    private DriverBankAccount activeAccountOf(Driver driver) {
        return driverBankAccountRepository.findByDriverIdAndIsActiveTrue(driver.getId())
                .orElse(null);
    }

    /** Copies this month's figures onto the settlement row. */
    private static void applyFigures(DriverSettlement settlement, DriverMonthSummaryResponse summary) {
        settlement.setGrossEarnings(summary.grossEarnings());
        settlement.setFeePercent(DriverEarningsService.FEE_PERCENT);
        settlement.setFeeAmount(summary.feeAmount());
        settlement.setNetAmount(summary.netAmount());
        settlement.setPaidCount(summary.paidCount());
        settlement.setUnpaidCount(summary.unpaidCount());
        settlement.setUnpaidAmount(summary.unpaidAmount());
    }

    /** One line per PAID invoice line, so the payout can always be explained. */
    private void writeSettlementLines(DriverSettlement settlement, Long driverId, LocalDate monthStart) {
        paymentInvoiceLineRepository.findForDriverMonth(driverId, monthStart).stream()
                .filter(line -> line.getInvoice().getStatus() == InvoiceStatus.PAID)
                .forEach(line -> driverSettlementLineRepository.save(DriverSettlementLine.builder()
                        .settlement(settlement)
                        .invoiceLine(line)
                        .amount(line.getAmount())
                        .build()));
    }

    /** Settlements from months already gone by, newest first. */
    @Transactional(readOnly = true)
    public List<DriverSettlement> getHistory(Long userId) {
        Driver driver = requireDriver(userId);

        return driverSettlementRepository
                .findByDriverIdAndSettlementMonthLessThanOrderBySettlementMonthDesc(
                        driver.getId(), YearMonth.now().atDay(1));
    }

    /**
     * Records that this driver reminded a parent about an unpaid invoice.
     *
     * <p>Sending the actual notification belongs to the notification module; this
     * only records that it was sent.
     */
    @Transactional
    public PaymentReminder sendReminder(Long userId, Long invoiceLineId) {
        Driver driver = requireDriver(userId);

        PaymentInvoiceLine line = paymentInvoiceLineRepository.findById(invoiceLineId)
                .filter(candidate -> candidate.getDriver().getId().equals(driver.getId()))
                .orElseThrow(() -> new PaymentException(LINE_NOT_FOUND, HttpStatus.NOT_FOUND));

        PaymentInvoice invoice = line.getInvoice();

        if (invoice.getStatus() == InvoiceStatus.PAID) {
            throw new PaymentException(ALREADY_PAID, HttpStatus.CONFLICT);
        }

        if (paymentReminderRepository.existsByInvoiceIdAndSentByDriverId(invoice.getId(), driver.getId())) {
            throw new PaymentException(REMINDER_ALREADY_SENT, HttpStatus.CONFLICT);
        }

        return paymentReminderRepository.save(PaymentReminder.builder()
                .invoice(invoice)
                .sentByDriver(driver)
                .build());
    }

    /** The code shown in the driver app, e.g. {@code PO-202610} for October 2026. */
    private String buildSettlementCode(YearMonth month, Long driverId) {
        String code = String.format("PO-%d%02d", month.getYear(), month.getMonthValue());
        // Keep the original code for the first driver. Codes are unique across all drivers.
        return driverSettlementRepository.findBySettlementCode(code).isPresent()
                ? code + "-" + driverId : code;
    }

    private Driver requireDriver(Long userId) {
        return paymentDriverRepository.findByUserId(userId)
                .orElseThrow(() -> new PaymentException(DRIVER_NOT_FOUND, HttpStatus.NOT_FOUND));
    }
}
