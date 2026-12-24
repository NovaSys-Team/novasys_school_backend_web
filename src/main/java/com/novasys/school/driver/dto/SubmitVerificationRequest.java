package com.novasys.school.driver.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SubmitVerificationRequest(
        @NotNull String vehicleType,
        @NotNull @Min(6) @Max(40) Integer seatCapacity
) {}
