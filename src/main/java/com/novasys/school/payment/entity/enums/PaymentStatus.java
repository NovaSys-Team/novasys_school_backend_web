package com.novasys.school.payment.entity.enums;

/** State of one payment attempt. */
public enum PaymentStatus {

    /** Being processed by the simulated gateway. */
    PROCESSING,

    /** Succeeded. The invoice is now paid. */
    CONFIRMED,

    /** Declined. Nothing was charged and the invoice is still owed. */
    FAILED
}
