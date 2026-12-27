package com.novasys.school.support.exception;

import org.springframework.http.HttpStatus;

/**
 * A ticket that this caller cannot see.
 *
 * <p>Deliberately 404 and not 403, whether the ticket is missing or simply
 * belongs to somebody else. A 403 would tell an attacker that the id is real,
 * which is how ids get probed. Same rule the parent/student API follows.
 */
public final class TicketNotFoundException extends SupportException {

    public static final String MESSAGE = "That ticket was not found.";

    public TicketNotFoundException() {
        super(MESSAGE, HttpStatus.NOT_FOUND);
    }
}
