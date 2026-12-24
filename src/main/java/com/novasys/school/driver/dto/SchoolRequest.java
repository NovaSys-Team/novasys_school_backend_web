package com.novasys.school.driver.dto;

import jakarta.validation.constraints.NotBlank;

public record SchoolRequest(
        @NotBlank String schoolName,
        @NotBlank String arriveAt,
        @NotBlank String leaveAt
) {}
