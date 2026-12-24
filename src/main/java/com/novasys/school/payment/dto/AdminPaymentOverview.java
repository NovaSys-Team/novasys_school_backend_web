package com.novasys.school.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AdminPaymentOverview(
        BigDecimal invoicedTotal, long invoicedCount,
        BigDecimal collectedTotal, BigDecimal collectedPercent,
        BigDecimal overdueTotal, long overdueCount,
        BigDecimal toSettleTotal, long settleDriverCount, LocalDate settlementDate) {
}
