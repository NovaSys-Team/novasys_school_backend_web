package com.novasys.school.driver.dto;

import java.time.LocalDateTime;

public record PricingResponse(
        Long pricingId,
        Integer pricePerKm,
        LocalDateTime updatedAt
) {}
