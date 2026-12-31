package com.novasys.school.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Body of PUT /api/driver/payments/pricing. */
public record UpdatePricingRequest(

        @NotNull(message = "Price per km is required")
        @DecimalMin(value = "1.00", message = "Price per km must be at least 1.00")
        BigDecimal pricePerKm
) {
}
