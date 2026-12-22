package com.novasys.school.tracking.exception;

import org.springframework.http.HttpStatus;

public class TrackingException extends RuntimeException {

    private final HttpStatus status;

    public TrackingException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
