package com.novasys.school.tracking.controller;

import com.novasys.school.tracking.dto.ApiResponse;
import com.novasys.school.tracking.dto.RouteDTO;
import com.novasys.school.tracking.service.DynamicRouteService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tracking/trips")
public class DynamicRouteController {

    private final DynamicRouteService dynamicRouteService;

    public DynamicRouteController(DynamicRouteService dynamicRouteService) {
        this.dynamicRouteService = dynamicRouteService;
    }

    @PostMapping("/{tripId}/absence/{studentId}")
    public ResponseEntity<ApiResponse<RouteDTO>> handleStudentAbsence(
            @PathVariable Long tripId,
            @PathVariable Long studentId) {
        RouteDTO route = dynamicRouteService.handleStudentAbsence(tripId, studentId);
        return ResponseEntity.ok(ApiResponse.ok(route, "Student excluded from trip route"));
    }

    @PostMapping("/{tripId}/return/{studentId}")
    public ResponseEntity<ApiResponse<RouteDTO>> handleStudentReturn(
            @PathVariable Long tripId,
            @PathVariable Long studentId) {
        RouteDTO route = dynamicRouteService.handleStudentReturn(tripId, studentId);
        return ResponseEntity.ok(ApiResponse.ok(route, "Student restored to trip route"));
    }

    @GetMapping("/{tripId}/route")
    public ResponseEntity<ApiResponse<RouteDTO>> getActiveRouteForTrip(
            @PathVariable Long tripId) {
        RouteDTO route = dynamicRouteService.getActiveRouteForTrip(tripId);
        return ResponseEntity.ok(ApiResponse.ok(route));
    }
}
