package com.novasys.school.payment.entity.enums;

/**
 * How one child's line looks to their driver: paid, still due, or past its due
 * date. Used both as the status shown on the row and as the filter the driver
 * app sends.
 */
public enum StudentPaymentFilter {

    /** The parent has paid this invoice. */
    PAID,

    /** Not paid yet, and not past the due date. */
    DUE,

    /** Not paid and the due date has passed. */
    OVERDUE
}
