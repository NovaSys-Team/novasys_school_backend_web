package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.Payment;
import com.novasys.school.payment.entity.enums.PaymentMethod;
import com.novasys.school.payment.entity.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One payment attempt. {@code simulated} is always true for now: no real money
 * moves and no card details are ever collected.
 */
public record PaymentResponse(
        String reference,
        String receiptNumber,
        PaymentStatus status,
        PaymentMethod method,
        BigDecimal amount,
        LocalDateTime paidAt,
        String failureReason,
        boolean simulated
) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getReference(),
                payment.getReceiptNumber(),
                payment.getStatus(),
                payment.getMethod(),
                payment.getAmount(),
                payment.getPaidAt(),
                payment.getFailureReason(),
                payment.isSimulated());
    }
}
