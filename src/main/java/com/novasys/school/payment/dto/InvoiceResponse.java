package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.enums.InvoiceStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** One month's bill for one parent, with a line per child. */
public record InvoiceResponse(
        Long id,
        String invoiceNo,
        LocalDate billingMonth,
        BigDecimal totalAmount,
        BigDecimal amountPaid,
        LocalDate dueDate,
        InvoiceStatus status,
        List<InvoiceLineResponse> lines
) {

    public static InvoiceResponse from(PaymentInvoice invoice) {
        return new InvoiceResponse(
                invoice.getId(),
                invoice.getInvoiceNo(),
                invoice.getBillingMonth(),
                invoice.getTotalAmount(),
                invoice.getAmountPaid(),
                invoice.getDueDate(),
                invoice.getStatus(),
                invoice.getLines().stream().map(InvoiceLineResponse::from).toList());
    }
}
