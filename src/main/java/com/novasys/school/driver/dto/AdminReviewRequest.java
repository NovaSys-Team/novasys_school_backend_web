package com.novasys.school.driver.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record AdminReviewRequest(
        @NotNull String decision,
        String note,
        String reviewerName,
        List<DocumentDecision> documents
) {
    public record DocumentDecision(
            @NotNull String documentType,
            @NotNull String status,
            String note
    ) {}
}
