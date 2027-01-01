package com.novasys.school.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The four cards at the top of the admin payments page.
 *
 * @param remindersSent how many reminders have been recorded against this
 *                      month's invoices, admin-sent and driver-sent together
 */
public record AdminPaymentOverview(
        BigDecimal invoicedTotal, long invoicedCount,
        BigDecimal collectedTotal, BigDecimal collectedPercent,
        BigDecimal overdueTotal, long overdueCount, long remindersSent,
        BigDecimal toSettleTotal, long settleDriverCount, LocalDate settlementDate) {
}
