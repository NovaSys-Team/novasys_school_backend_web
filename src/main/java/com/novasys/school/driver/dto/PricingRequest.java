package com.novasys.school.driver.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record PricingRequest(
        @NotNull @Min(1) Integer pricePerKm
) {}
