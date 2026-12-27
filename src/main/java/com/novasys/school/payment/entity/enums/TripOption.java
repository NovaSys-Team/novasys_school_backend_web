package com.novasys.school.payment.entity.enums;

import java.math.BigDecimal;

/**
 * Which daily trips a child uses, and what that does to the monthly fee.
 *
 * <p>From the driver's pricing screen: "Morning or afternoon only - 60% of
 * full fee".
 */
public enum TripOption {

    BOTH_TRIPS(new BigDecimal("1.00")),
    MORNING(new BigDecimal("0.60")),
    AFTERNOON(new BigDecimal("0.60"));

    private final BigDecimal factor;

    TripOption(BigDecimal factor) {
        this.factor = factor;
    }

    /** Multiplier applied to distance x price per km. */
    public BigDecimal getFactor() {
        return factor;
    }
}
