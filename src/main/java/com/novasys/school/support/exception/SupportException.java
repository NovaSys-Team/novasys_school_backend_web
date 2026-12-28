package com.novasys.school.support.exception;

import org.springframework.http.HttpStatus;

/** An expected error in the support API, with the HTTP status to return. */
public class SupportException extends RuntimeException {

    private final HttpStatus status;

    public SupportException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
