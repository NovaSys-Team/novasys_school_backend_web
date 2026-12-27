package com.novasys.school.support.entity.enums;

/** Who wrote one message in a ticket's timeline. */
public enum SenderRole {

    /** The parent who owns the ticket. */
    PARENT,

    /** The driver who owns the ticket. */
    DRIVER,

    /** An admin, replying from the admin console. */
    ADMIN,

    /** NovaSys itself. Used for the opening "Submitted successfully" line. */
    SYSTEM
}
