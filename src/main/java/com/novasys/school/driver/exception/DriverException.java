package com.novasys.school.driver.exception;

import org.springframework.http.HttpStatus;

public class DriverException extends RuntimeException {

    private final HttpStatus status;

    public DriverException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
