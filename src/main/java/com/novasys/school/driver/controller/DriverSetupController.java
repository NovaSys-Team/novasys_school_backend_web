package com.novasys.school.driver.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.driver.dto.*;
import com.novasys.school.driver.service.DriverSetupService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/driver/setup")
public class DriverSetupController {

    private final DriverSetupService service;

    public DriverSetupController(DriverSetupService service) {
        this.service = service;
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<SetupStatusResponse>> status(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok(service.getSetupStatus(user.id())));
    }

    @PostMapping("/complete")
    public ResponseEntity<ApiResponse<SetupStatusResponse>> complete(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(
                ApiResponse.ok(service.completeSetup(user.id()), "Setup completed."));
    }

    // --- Pricing ---

    @PutMapping("/pricing")
    public ResponseEntity<ApiResponse<PricingResponse>> setPricing(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody PricingRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(service.setPricing(user.id(), request), "Pricing saved."));
    }

    @GetMapping("/pricing")
    public ResponseEntity<ApiResponse<PricingResponse>> getPricing(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok(service.getPricing(user.id())));
    }

    // --- Schools ---

    @GetMapping("/schools")
    public ResponseEntity<ApiResponse<List<SchoolResponse>>> listSchools(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok(service.getSchools(user.id())));
    }

    @PostMapping("/schools")
    public ResponseEntity<ApiResponse<SchoolResponse>> addSchool(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody SchoolRequest request) {
        SchoolResponse response = service.addSchool(user.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "School added."));
    }

    @DeleteMapping("/schools/{id}")
    public ResponseEntity<ApiResponse<Void>> removeSchool(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") Long id) {
        service.removeSchool(user.id(), id);
        return ResponseEntity.ok(ApiResponse.ok(null, "School removed."));
    }

    // --- Areas ---

    @GetMapping("/areas")
    public ResponseEntity<ApiResponse<List<String>>> listAreas(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok(service.getAreas(user.id())));
    }

    @PostMapping("/areas")
    public ResponseEntity<ApiResponse<String>> addArea(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AreaRequest request) {
        String name = service.addArea(user.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(name, "Area added."));
    }

    @DeleteMapping("/areas/{name}")
    public ResponseEntity<ApiResponse<Void>> removeArea(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("name") String name) {
        service.removeArea(user.id(), name);
        return ResponseEntity.ok(ApiResponse.ok(null, "Area removed."));
    }
}
