package com.novasys.school.payment.dto;

import com.novasys.school.entity.Driver;
import com.novasys.school.payment.entity.enums.TripOption;

import java.math.BigDecimal;

/**
 * The result of one monthly fee calculation for one child.
 *
 * <p>Every value here is a snapshot taken at the moment of calculation. The
 * distance, the rate and the trip option are copied onto the invoice line so a
 * later price change cannot rewrite an old invoice.
 */
public record FeeBreakdown(
        Driver driver,
        BigDecimal distanceKm,
        BigDecimal ratePerKm,
        TripOption tripOption,
        BigDecimal amount
) {
}
