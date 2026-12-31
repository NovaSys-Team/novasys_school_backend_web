package com.novasys.school.support.entity.enums;

/**
 * The parent's "what is this about?" choice. Parent tickets only - a driver
 * ticket uses {@link TicketTopic} instead and leaves this null.
 *
 * <p>Mirrors {@code SupportCategory} in the parent app.
 */
public enum TicketCategory {

    /** Payment. */
    PAYMENT,

    /** Driver and route. */
    DRIVER,

    /** Pickup / drop. */
    PICKUP,

    /** Account. */
    ACCOUNT,

    /** Complaint. */
    COMPLAINT,

    /** Other. */
    OTHER
}
