package com.novasys.school.driver.dto;

import jakarta.validation.constraints.NotBlank;

public record AreaRequest(
        @NotBlank String areaName
) {}
