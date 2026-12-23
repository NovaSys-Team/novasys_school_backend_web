package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.enums.StudentPaymentFilter;
import com.novasys.school.payment.entity.enums.TripOption;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One child's line as their driver sees it on the students screen. */
public record DriverStudentPaymentResponse(
        Long invoiceLineId,
        String studentName,
        String parentName,
        BigDecimal amount,
        BigDecimal distanceKm,
        TripOption tripOption,
        LocalDate dueDate,
        StudentPaymentFilter status
) {
}
