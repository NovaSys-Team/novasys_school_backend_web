package com.novasys.school.parent.exception;

import com.novasys.school.tracking.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns errors from the parent controllers into ApiResponse JSON. Only covers this package. */
@RestControllerAdvice(basePackages = "com.novasys.school.parent")
public class ParentExceptionHandler {

    @ExceptionHandler(ParentException.class)
    public ResponseEntity<ApiResponse<Void>> handleParentException(ParentException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(ApiResponse.error(ex.getMessage()));
    }
}
