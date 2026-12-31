package com.novasys.school.driver.exception;

import com.novasys.school.tracking.dto.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Turns anything thrown by a driver controller into an ApiResponse.
 *
 * <p>Only the driver package is advised, so nothing here changes what the
 * parent, admin or tracking endpoints return.
 */
@RestControllerAdvice(basePackages = "com.novasys.school.driver")
public class DriverExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(DriverExceptionHandler.class);

    /** What we meant to say: these messages are written to be read by a driver. */
    @ExceptionHandler(DriverException.class)
    public ResponseEntity<ApiResponse<Void>> handle(DriverException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(ApiResponse.error(ex.getMessage()));
    }

    /**
     * A failed @Valid check. The default response quotes the rejected value
     * back at the driver ("rejected value []"), so send just the message the
     * annotation carries, for the first field that failed.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .orElse("Please check the details you entered.");
        return ResponseEntity.badRequest().body(ApiResponse.error(message));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleTooLarge(MaxUploadSizeExceededException ex) {
        log.warn("Upload rejected: larger than the configured limit", ex);
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(ApiResponse.error("That file is too large."));
    }

    /**
     * Anything we did not foresee. A database constraint breaking used to
     * reach the phone in full, naming the column and the SQL, which tells an
     * attacker about the schema and tells the driver nothing. The detail goes
     * to the server log, where we can actually read it.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex) {
        log.error("Unhandled exception in a driver endpoint", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("Something went wrong. Please try again."));
    }
}
