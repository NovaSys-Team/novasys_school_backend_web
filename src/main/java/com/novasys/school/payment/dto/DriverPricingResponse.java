package com.novasys.school.payment.dto;

import com.novasys.school.driver.entity.DriverPricing;

import java.math.BigDecimal;

/**
 * What a driver currently charges per kilometre, per month.
 *
 * <p>The stored column is an {@code Integer} (Samani's
 * {@code driver.entity.DriverPricing} owns the {@code driver_pricing} table), but
 * the driver app has always been sent a decimal here, so the value is widened on
 * the way out and the JSON shape is unchanged.
 */
public record DriverPricingResponse(BigDecimal pricePerKm) {

    public static DriverPricingResponse from(DriverPricing pricing) {
        return new DriverPricingResponse(BigDecimal.valueOf(pricing.getPricePerKm()));
    }
}
