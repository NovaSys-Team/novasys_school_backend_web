package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.SettlementStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public record AdminPayments(YearMonth month, AdminPaymentOverview overview,
                            List<Invoice> invoices, List<Settlement> settlements) {

    public record Invoice(Long invoiceId, String invoiceNo, String parentName, String studentNames,
                          String driverNames, BigDecimal totalAmount, LocalDate dueDate, InvoiceStatus status) {
        public String tone() {
            return switch (status) {
                case PAID -> "success";
                case OVERDUE, FAILED -> "danger";
                case PARTIAL -> "teal";
                case PENDING -> "warning";
            };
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

    public String monthName() {
        return month.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH));
    }

    public InvoiceStatus[] statuses() {
        return InvoiceStatus.values();
    }
}
