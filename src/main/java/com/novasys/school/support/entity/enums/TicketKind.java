package com.novasys.school.support.entity.enums;

/**
 * What kind of thing the ticket is. Shared by parents and drivers, so it carries
 * both the parent kinds and the driver kinds
 * ({@code DriverTicketKind} in the driver app).
 */
public enum TicketKind {

    /** Something went wrong and the person is unhappy about it. */
    COMPLAINT,

    /** A request to change something: pickup point, time, or driver. */
    SERVICE_REQUEST,

    /** A parent's problem with an invoice or a payment. */
    PAYMENT_ISSUE,

    /** A driver's problem with a monthly payout. */
    PAYOUT_ISSUE
}
