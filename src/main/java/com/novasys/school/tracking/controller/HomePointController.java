package com.novasys.school.tracking.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.tracking.dto.ApiResponse;
import com.novasys.school.tracking.dto.HomePointRequest;
import com.novasys.school.tracking.dto.HomePointResponse;
import com.novasys.school.tracking.service.HomePointService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The driver's own home point: where the van starts and parks.
 *
 * <p>The driver is taken from the JWT, never from the request, so a driver
 * can only ever read or move their own home point.
 */
@RestController
@RequestMapping("/api/driver/home-point")
public class HomePointController {

    private final HomePointService service;

    public HomePointController(HomePointService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<HomePointResponse>> getHomePoint(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok(service.getHomePoint(user.id())));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<HomePointResponse>> saveHomePoint(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody HomePointRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(service.saveHomePoint(user.id(), request), "Home point saved."));
    }
}
