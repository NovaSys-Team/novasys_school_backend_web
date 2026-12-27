package com.novasys.school.driver.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.driver.dto.VehicleResponse;
import com.novasys.school.driver.dto.VehicleResponse.VehiclePhotoInfo;
import com.novasys.school.driver.dto.VehicleSetupRequest;
import com.novasys.school.driver.service.DriverVehicleService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/driver/vehicle")
public class DriverVehicleController {

    private final DriverVehicleService service;

    public DriverVehicleController(DriverVehicleService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<VehicleResponse>> setup(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody VehicleSetupRequest request) {
        VehicleResponse response = service.setupVehicle(user.id(), request);
        return ResponseEntity.ok(ApiResponse.ok(response, "Vehicle saved."));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<VehicleResponse>> get(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok(service.getVehicle(user.id())));
    }

    @PostMapping(path = "/photos/{label}", consumes = "multipart/form-data")
    public ResponseEntity<ApiResponse<VehiclePhotoInfo>> uploadPhoto(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("label") String label,
            @RequestParam("file") MultipartFile file) {
        VehiclePhotoInfo info = service.uploadVehiclePhoto(user.id(), label, file);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(info, "Photo uploaded."));
    }
}
