package com.novasys.school.driver.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.driver.dto.DriverProfileRequest;
import com.novasys.school.driver.dto.DriverProfileResponse;
import com.novasys.school.driver.service.DriverProfileService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/driver/profile")
public class DriverProfileController {

    private final DriverProfileService service;

    public DriverProfileController(DriverProfileService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<DriverProfileResponse>> get(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok(service.getProfile(user.id())));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<DriverProfileResponse>> update(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody DriverProfileRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(service.updateProfile(user.id(), request), "Profile updated."));
    }

    @PostMapping(path = "/photo", consumes = "multipart/form-data")
    public ResponseEntity<ApiResponse<String>> uploadPhoto(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam("file") MultipartFile file) {
        String url = service.uploadPhoto(user.id(), file);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(url, "Photo uploaded."));
    }
}
