package com.novasys.school.driver.dto;

public record DriverProfileResponse(
        Long driverId,
        String firstName,
        String lastName,
        String phone,
        String email,
        String nic,
        String licenseNo,
        String address,
        String bankName,
        String bankBranch,
        String accountNumber,
        String accountHolder,
        String photoUrl,
        boolean profileCompleted,
        boolean setupCompleted,
        String verificationStatus
) {}
