package com.novasys.school.support.entity.enums;

/**
 * Who opened the ticket. Only a parent or a driver can open one, so this is a
 * narrower enum than {@link SenderRole}, which also covers the admin and the
 * system. Keeping them apart means a ticket can never be recorded as "raised by
 * SYSTEM" by accident.
 */
public enum TicketRaiser {

    /** A parent opened it, from the parent app. */
    PARENT,

    /** A driver opened it, from the driver app. */
    DRIVER
}
