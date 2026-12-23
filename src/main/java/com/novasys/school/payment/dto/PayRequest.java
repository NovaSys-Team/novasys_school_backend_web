package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.enums.PaymentMethod;
import jakarta.validation.constraints.NotNull;

/**
 * Body of POST /api/parent/payments/{invoiceId}/pay.
 *
 * <p>There is deliberately no amount field. The amount is always taken from the
 * invoice on the server, never from the client.
 *
 * <p>{@code simulateFailure} lets the team demonstrate a declined payment while
 * no real gateway is connected.
 */
public record PayRequest(
        @NotNull(message = "Payment method is required")
        PaymentMethod method,
        boolean simulateFailure
) {
}
