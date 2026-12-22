package com.novasys.school.auth.exception;

import org.springframework.http.HttpStatus;

/** An expected auth error (for example a duplicate email) with the HTTP status to return. */
public class AuthException extends RuntimeException {

    private final HttpStatus status;

    public AuthException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
