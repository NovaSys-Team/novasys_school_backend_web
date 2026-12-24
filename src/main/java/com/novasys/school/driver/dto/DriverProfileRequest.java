package com.novasys.school.driver.dto;

import jakarta.validation.constraints.NotBlank;

public record DriverProfileRequest(
        @NotBlank String firstName,
        @NotBlank String lastName,
        @NotBlank String phone,
        String nic,
        String licenseNo,
        String address,
        String bankName,
        String bankBranch,
        String accountNumber,
        String accountHolder
) {}
