package com.novasys.school.payment.dto;

import java.math.BigDecimal;
import java.time.YearMonth;

/**
 * The driver's earnings for one month.
 *
 * <p>{@code grossEarnings} is only money parents have actually paid.
 * {@code unpaidAmount} is what is still owed and is NOT part of the payout.
 */
public record DriverMonthSummaryResponse(
        YearMonth month,
        BigDecimal grossEarnings,
        BigDecimal feePercent,
        BigDecimal feeAmount,
        BigDecimal netAmount,
        int paidCount,
        int unpaidCount,
        BigDecimal unpaidAmount
) {
}
