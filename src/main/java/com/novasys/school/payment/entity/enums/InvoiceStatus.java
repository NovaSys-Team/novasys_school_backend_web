package com.novasys.school.payment.entity.enums;

/** State of a parent's monthly invoice, as shown in the admin console. */
public enum InvoiceStatus {

    /** Not paid yet and not past its due date. */
    PENDING,

    /** Paid in full. */
    PAID,

    /** Not paid and the due date has passed. */
    OVERDUE,

    /** Partly paid: some money received, a balance remains. */
    PARTIAL,

    /** The last payment attempt was declined. */
    FAILED
}
