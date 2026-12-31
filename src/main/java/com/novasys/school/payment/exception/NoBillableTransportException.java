package com.novasys.school.payment.exception;

import org.springframework.http.HttpStatus;

/** Missing transport or pricing is expected while a family is setting up. */
public final class NoBillableTransportException extends PaymentException {
    public NoBillableTransportException(String message) {
        super(message, HttpStatus.UNPROCESSABLE_CONTENT);
    }
}
