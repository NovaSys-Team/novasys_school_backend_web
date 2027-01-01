package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.SettlementStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public record AdminPayments(YearMonth month, AdminPaymentOverview overview,
                            List<Invoice> invoices, List<Settlement> settlements) {

    /**
     * @param reminderSentAt when this invoice was last reminded about, by an
     *                       admin or by its driver, or null if never
     */
    public record Invoice(Long invoiceId, String invoiceNo, String parentName, String studentNames,
                          String driverNames, BigDecimal totalAmount, LocalDate dueDate,
                          InvoiceStatus status, LocalDateTime reminderSentAt) {
        public String tone() {
            return switch (status) {
                case PAID -> "success";
                case OVERDUE, FAILED -> "danger";
                case PARTIAL -> "teal";
                case PENDING -> "warning";
            };
        }

        /** True when a reminder may still be sent for this invoice today. */
        public boolean canRemind() {
            return (status == InvoiceStatus.PENDING || status == InvoiceStatus.OVERDUE)
                    && !remindedToday();
        }

        /** True when a reminder was already recorded for this invoice today. */
        public boolean remindedToday() {
            return reminderSentAt != null && reminderSentAt.toLocalDate().isEqual(LocalDate.now());
        }
    }

    public record Settlement(String driverName, String settlementCode, LocalDate settlementMonth,
                             BigDecimal grossEarnings, BigDecimal feePercent, BigDecimal feeAmount,
                             BigDecimal netAmount, SettlementStatus status) {
        public String tone() {
            return switch (status) {
                case DRAFT -> "muted";
                case SCHEDULED -> "teal";
                case PROCESSING -> "warning";
                case PAID -> "success";
                case FAILED -> "danger";
            };
        }
    }

    public String money(BigDecimal amount) {
        return String.format(Locale.ENGLISH, "LKR %,.2f", amount);
    }

    public String date(LocalDate date) {
        return date.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH));
    }

    /** When a reminder was recorded, e.g. "22 Oct 14:30". */
    public String dateTime(LocalDateTime when) {
        return when.format(DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ENGLISH));
    }

    public String monthName() {
        return month.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH));
    }

    /**
     * A count next to its noun, e.g. "1 invoice" but "2 invoices".
     *
     * <p>Every noun this page counts takes a plain "s". If one ever needs a
     * different plural, pass it in rather than teaching this method English.
     */
    public String plural(long count, String noun) {
        return count + " " + (count == 1 ? noun : noun + "s");
    }

    /** The month as the generate button spells it, e.g. "October 2026". */
    public String monthLabel() {
        return month.format(DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH));
    }

    public InvoiceStatus[] statuses() {
        return InvoiceStatus.values();
    }
}
