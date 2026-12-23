package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.PaymentInvoice;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * What the parent's payment screen shows at the top: how much is owed in total,
 * the invoice to pay next, and when it falls due.
 */
public record PaymentSummaryResponse(
        BigDecimal outstanding,
        InvoiceResponse currentInvoice,
        LocalDate nearestDueDate
) {

    /** {@code currentInvoice} may be null when the parent owes nothing. */
    public static PaymentSummaryResponse from(BigDecimal outstanding, PaymentInvoice currentInvoice) {
        return new PaymentSummaryResponse(
                outstanding,
                currentInvoice == null ? null : InvoiceResponse.from(currentInvoice),
                currentInvoice == null ? null : currentInvoice.getDueDate());
    }
}
