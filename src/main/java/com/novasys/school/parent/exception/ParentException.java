package com.novasys.school.parent.exception;

import org.springframework.http.HttpStatus;

/** An expected error in the parent API, with the HTTP status to return. */
public class ParentException extends RuntimeException {

    private final HttpStatus status;

    public ParentException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
