package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.PaymentInvoiceLine;
import com.novasys.school.payment.entity.enums.TripOption;

import java.math.BigDecimal;

/** One child's line on a parent's invoice, e.g. "Sanuli . Ruwan J. . both trips  8,500.00". */
public record InvoiceLineResponse(
        Long studentId,
        String studentName,
        String driverName,
        TripOption tripOption,
        BigDecimal distanceKm,
        BigDecimal ratePerKm,
        BigDecimal amount
) {

    public static InvoiceLineResponse from(PaymentInvoiceLine line) {
        return new InvoiceLineResponse(
                line.getStudent().getId(),
                line.getStudent().getFullName(),
                line.getDriver().getUser().getFullName(),
                line.getTripOption(),
                line.getDistanceKm(),
                line.getRatePerKm(),
                line.getAmount());
    }
}
