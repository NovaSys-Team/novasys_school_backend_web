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
 * no real gateway is connected. It is optional: leaving it out of the body
 * means a normal payment.
 */
public record PayRequest(
        @NotNull(message = "Payment method is required")
        PaymentMethod method,

        /*
         * Boolean, not boolean, on purpose. Jackson cannot put a missing field
         * into a primitive, so with a plain boolean a body of
         * {"method":"CARD"} - which is all a normal payment needs - was
         * refused with "400 Cannot map null into type boolean". The compact
         * constructor below turns a missing value into false, so the rest of
         * the code still sees a plain true or false.
         */
        Boolean simulateFailure
) {

    public PayRequest {
        simulateFailure = Boolean.TRUE.equals(simulateFailure);
    }
}
