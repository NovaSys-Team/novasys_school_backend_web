package com.novasys.school.tracking.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.tracking.dto.ApiResponse;
import com.novasys.school.tracking.dto.RouteDTO;
import com.novasys.school.tracking.security.TrackingAccessService;
import com.novasys.school.tracking.service.DynamicRouteService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tracking/trips")
public class DynamicRouteController {

    private final DynamicRouteService dynamicRouteService;
    private final TrackingAccessService access;

    public DynamicRouteController(DynamicRouteService dynamicRouteService, TrackingAccessService access) {
        this.dynamicRouteService = dynamicRouteService;
        this.access = access;
    }

    @PostMapping("/{tripId}/absence/{studentId}")
    public ResponseEntity<ApiResponse<RouteDTO>> handleStudentAbsence(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long tripId,
            @PathVariable Long studentId) {
        access.requireParentOf(user, studentId);
        RouteDTO route = access.visibleTo(user, dynamicRouteService.handleStudentAbsence(tripId, studentId));
        return ResponseEntity.ok(ApiResponse.ok(route, "Student excluded from trip route"));
    }

    @PostMapping("/{tripId}/return/{studentId}")
    public ResponseEntity<ApiResponse<RouteDTO>> handleStudentReturn(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long tripId,
            @PathVariable Long studentId) {
        access.requireParentOf(user, studentId);
        RouteDTO route = access.visibleTo(user, dynamicRouteService.handleStudentReturn(tripId, studentId));
        return ResponseEntity.ok(ApiResponse.ok(route, "Student restored to trip route"));
    }

    @GetMapping("/{tripId}/route")
    public ResponseEntity<ApiResponse<RouteDTO>> getActiveRouteForTrip(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long tripId) {
        access.requireTripViewer(user, tripId);
        RouteDTO route = access.visibleTo(user, dynamicRouteService.getActiveRouteForTrip(tripId));
        return ResponseEntity.ok(ApiResponse.ok(route));
    }
}
