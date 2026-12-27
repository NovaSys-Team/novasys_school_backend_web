package com.novasys.school.driver.dto;

import java.time.LocalDateTime;
import java.util.List;

public record VehicleResponse(
        Long vehicleId,
        String make,
        String model,
        String year,
        String plateNumber,
        String color,
        Integer seatCapacity,
        Integer availableSeats,
        String vehicleType,
        boolean acAvailable,
        boolean femaleAttendant,
        List<VehiclePhotoInfo> photos
) {
    public record VehiclePhotoInfo(
            String label,
            String storedPath,
            LocalDateTime uploadedAt
    ) {}
}
