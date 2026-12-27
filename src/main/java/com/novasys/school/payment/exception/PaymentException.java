package com.novasys.school.payment.exception;

import org.springframework.http.HttpStatus;

/** An expected error in the payment API, with the HTTP status to return. */
public class PaymentException extends RuntimeException {

    private final HttpStatus status;

    public PaymentException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
