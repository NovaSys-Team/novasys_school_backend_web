package com.novasys.school.driver.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.driver.dto.AdminReviewRequest;
import com.novasys.school.driver.dto.VerificationStatusResponse;
import com.novasys.school.driver.exception.DriverException;
import com.novasys.school.driver.service.DriverVerificationService;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Admin review of driver verification submissions. This endpoint lives outside
 * {@code /api/driver/**} so it does not go through the DRIVER-only security chain;
 * the open SecurityConfig chain handles it, and the controller checks ADMIN role manually.
 */
@RestController
@RequestMapping("/api/verification-review")
public class VerificationReviewController {

    private final DriverVerificationService service;

    public VerificationReviewController(DriverVerificationService service) {
        this.service = service;
    }

    @PostMapping("/{driverId}")
    public ResponseEntity<ApiResponse<VerificationStatusResponse>> review(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("driverId") Long driverId,
            @Valid @RequestBody AdminReviewRequest request) {
        if (user == null) {
            throw new DriverException("Authentication required.", HttpStatus.UNAUTHORIZED);
        }
        if (user.role() != Role.ADMIN) {
            throw new DriverException("Admin access required.", HttpStatus.FORBIDDEN);
        }
        VerificationStatusResponse response = service.adminReview(driverId, request);
        return ResponseEntity.ok(ApiResponse.ok(response, "Review saved."));
    }
}
