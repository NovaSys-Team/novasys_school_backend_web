package com.novasys.school.support.entity.enums;

/**
 * Where a support ticket has got to.
 *
 * <p>The same five values the Flutter apps use ({@code TicketStatus} in
 * {@code lib/features/parent/models/support.dart}). RESOLVED, APPROVED and
 * REJECTED are the three closed states: a ticket in any of them no longer
 * counts as open work for the admin.
 */
public enum TicketStatus {

    /** Just raised. Waiting for an admin to look at it. */
    PENDING,

    /** An admin has picked it up and is working on it. */
    IN_PROGRESS,

    /** Dealt with. Used for complaints and general questions. */
    RESOLVED,

    /** The request was granted. Used for service requests. */
    APPROVED,

    /** The request was turned down. Used for service requests. */
    REJECTED;

    /** True when no more work is expected on this ticket. */
    public boolean isClosed() {
        return this == RESOLVED || this == APPROVED || this == REJECTED;
    }
}
