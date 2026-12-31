package com.novasys.school.tracking.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.tracking.dto.ApiResponse;
import com.novasys.school.tracking.dto.GeofenceDTO;
import com.novasys.school.tracking.dto.GeofenceEventDTO;
import com.novasys.school.tracking.security.TrackingAccessService;
import com.novasys.school.tracking.service.GeofenceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tracking/geofences")
public class GeofenceController {

    private final GeofenceService geofenceService;
    private final TrackingAccessService access;

    public GeofenceController(GeofenceService geofenceService, TrackingAccessService access) {
        this.geofenceService = geofenceService;
        this.access = access;
    }

    @PostMapping("/route/{routeId}")
    public ResponseEntity<ApiResponse<List<GeofenceDTO>>> createGeofencesForRoute(
            @PathVariable Long routeId) {
        List<GeofenceDTO> created = geofenceService.createGeofencesForRoute(routeId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, created.size() + " geofences created"));
    }

    @PostMapping("/stop/{routeStopId}")
    public ResponseEntity<ApiResponse<GeofenceDTO>> createGeofenceForStop(
            @PathVariable Long routeStopId,
            @RequestParam(required = false) Integer arrivalRadius,
            @RequestParam(required = false) Integer departureRadius) {
        GeofenceDTO geofence = geofenceService.createGeofenceForStop(
                routeStopId, arrivalRadius, departureRadius);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(geofence, "Geofence created"));
    }

    @GetMapping("/route/{routeId}")
    public ResponseEntity<ApiResponse<List<GeofenceDTO>>> getGeofencesByRoute(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long routeId) {
        access.requireRouteDriver(user, routeId);
        List<GeofenceDTO> geofences = geofenceService.getGeofencesByRoute(routeId);
        return ResponseEntity.ok(ApiResponse.ok(geofences));
    }

    @GetMapping("/events/trip/{tripId}")
    public ResponseEntity<ApiResponse<List<GeofenceEventDTO>>> getGeofenceEvents(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long tripId) {
        access.requireTripDriver(user, tripId);
        List<GeofenceEventDTO> events = geofenceService.getGeofenceEvents(tripId);
        return ResponseEntity.ok(ApiResponse.ok(events));
    }

    @PutMapping("/{geofenceId}")
    public ResponseEntity<ApiResponse<GeofenceDTO>> updateGeofence(
            @PathVariable Long geofenceId,
            @RequestParam(required = false) Integer arrivalRadius,
            @RequestParam(required = false) Integer departureRadius) {
        GeofenceDTO updated = geofenceService.updateGeofence(
                geofenceId, arrivalRadius, departureRadius);
        return ResponseEntity.ok(ApiResponse.ok(updated, "Geofence updated"));
    }

    @DeleteMapping("/{geofenceId}")
    public ResponseEntity<ApiResponse<Void>> deactivateGeofence(
            @PathVariable Long geofenceId) {
        geofenceService.deactivateGeofence(geofenceId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Geofence deactivated"));
    }
}
