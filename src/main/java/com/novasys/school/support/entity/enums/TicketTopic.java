package com.novasys.school.support.entity.enums;

/**
 * The driver's "what is this about?" choice. Driver tickets only - a parent
 * ticket uses {@link TicketCategory} instead and leaves this null.
 *
 * <p>Mirrors {@code DriverHelpTopic} in the driver app.
 */
public enum TicketTopic {

    /** Money coming in from parents. */
    PAYMENTS,

    /** The monthly payout from NovaSys. */
    PAYOUTS,

    /** The vehicle's fitness certificate. */
    FITNESS_CERTIFICATE,

    /** The route itself. */
    ROUTE,

    /** Reporting an absence. */
    ABSENCE,

    /** Other. */
    OTHER
}
