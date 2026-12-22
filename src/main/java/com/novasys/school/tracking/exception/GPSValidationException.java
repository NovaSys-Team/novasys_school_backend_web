package com.novasys.school.tracking.exception;

import org.springframework.http.HttpStatus;

public class GPSValidationException extends TrackingException {

    public GPSValidationException(String message) {
        super(message, HttpStatus.BAD_REQUEST);
    }
}
