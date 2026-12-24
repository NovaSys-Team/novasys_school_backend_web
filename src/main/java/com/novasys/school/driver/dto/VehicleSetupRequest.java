package com.novasys.school.driver.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record VehicleSetupRequest(
        @NotBlank String make,
        @NotBlank String model,
        @NotBlank String year,
        @NotBlank String plateNumber,
        @NotNull @Min(6) @Max(40) Integer seatCapacity,
        boolean acAvailable,
        boolean femaleAttendant,
        String color
) {}
