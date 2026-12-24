package com.novasys.school.driver.exception;

import com.novasys.school.tracking.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.novasys.school.driver")
public class DriverExceptionHandler {

    @ExceptionHandler(DriverException.class)
    public ResponseEntity<ApiResponse<Void>> handle(DriverException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(ApiResponse.error(ex.getMessage()));
    }
}
