package com.novasys.school.support.entity.enums;

/**
 * Which change a SERVICE_REQUEST asks for. Null on every other kind of ticket.
 *
 * <p>Mirrors {@code ServiceType} in the parent app. When this is set the ticket
 * must also carry a reason, which is why the reason field is validated together
 * with this one.
 */
public enum ServiceType {

    /** Pickup / drop-off change. */
    PICKUP,

    /** Pickup time change. */
    TIME,

    /** Driver change. */
    DRIVER
}
