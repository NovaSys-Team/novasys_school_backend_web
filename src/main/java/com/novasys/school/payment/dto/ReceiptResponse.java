package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.Payment;
import com.novasys.school.payment.entity.enums.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** The receipt a parent sees after a confirmed payment. */
public record ReceiptResponse(
        String receiptNumber,
        String reference,
        LocalDateTime paidAt,
        PaymentMethod method,
        BigDecimal amount,
        String parentName,
        InvoiceResponse invoice
) {

    public static ReceiptResponse from(Payment payment) {
        return new ReceiptResponse(
                payment.getReceiptNumber(),
                payment.getReference(),
                payment.getPaidAt(),
                payment.getMethod(),
                payment.getAmount(),
                payment.getParent().getFullName(),
                InvoiceResponse.from(payment.getInvoice()));
    }
}
