package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.DriverPricing;

import java.math.BigDecimal;

/** What a driver currently charges per kilometre, per month. */
public record DriverPricingResponse(BigDecimal pricePerKm) {

    public static DriverPricingResponse from(DriverPricing pricing) {
        return new DriverPricingResponse(pricing.getPricePerKm());
    }
}
