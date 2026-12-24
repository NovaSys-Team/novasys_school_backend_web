package com.novasys.school.driver.dto;

public record SetupStatusResponse(
        boolean profileCompleted,
        boolean vehicleCompleted,
        boolean pricingCompleted,
        boolean schoolsCompleted,
        boolean areasCompleted,
        boolean setupCompleted
) {}
