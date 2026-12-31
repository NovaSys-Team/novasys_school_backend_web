package com.novasys.school.driver.dto;

public record SchoolResponse(
        Long id,
        String schoolName,
        String arriveAt,
        String leaveAt
) {}
