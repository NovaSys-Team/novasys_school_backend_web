package com.novasys.school.driver.dto;

import java.time.LocalDateTime;
import java.util.List;

public record VerificationStatusResponse(
        Long driverId,
        String verificationStatus,
        String vehicleType,
        Integer seatCapacity,
        List<DocumentInfo> documents,
        String reviewNote,
        String reviewedBy,
        LocalDateTime submittedAt,
        LocalDateTime reviewedAt
) {
    public record DocumentInfo(
            String documentType,
            String documentStatus,
            String rejectionNote,
            String originalFileName,
            LocalDateTime uploadedAt
    ) {}
}
