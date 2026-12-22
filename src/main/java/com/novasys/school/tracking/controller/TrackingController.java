package com.novasys.school.tracking.controller;

import com.novasys.school.tracking.dto.ApiResponse;
import com.novasys.school.tracking.dto.GPSLocationDTO;
import com.novasys.school.tracking.dto.GPSLocationResponseDTO;
import com.novasys.school.tracking.dto.GeofenceEventDTO;
import com.novasys.school.tracking.dto.LocationUpdateDTO;
import com.novasys.school.tracking.dto.TrackingStatusDTO;
import com.novasys.school.tracking.entity.GPSLocation;
import com.novasys.school.tracking.service.GeofenceService;
import com.novasys.school.tracking.service.TrackingService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/tracking")
public class TrackingController {

    private final TrackingService trackingService;
    private final GeofenceService geofenceService;

    public TrackingController(TrackingService trackingService,
                              GeofenceService geofenceService) {
        this.trackingService = trackingService;
        this.geofenceService = geofenceService;
    }

    @PostMapping("/location")
    public ResponseEntity<ApiResponse<GPSLocationResponseDTO>> receiveLocation(
            @Valid @RequestBody GPSLocationDTO dto) {
        GPSLocation saved = trackingService.receiveGPSUpdate(dto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(GPSLocationResponseDTO.from(saved), "Location recorded"));
    }

    @GetMapping("/trips/{tripId}/location/latest")
    public ResponseEntity<ApiResponse<LocationUpdateDTO>> getLatestLocation(
            @PathVariable Long tripId) {
        LocationUpdateDTO location = trackingService.getLatestLocation(tripId);
        return ResponseEntity.ok(ApiResponse.ok(location));
    }

    @GetMapping("/trips/{tripId}/location/history")
    public ResponseEntity<ApiResponse<List<GPSLocationResponseDTO>>> getLocationHistory(
            @PathVariable Long tripId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {

        if (from == null) {
            from = LocalDateTime.now().minusHours(1);
        }
        if (to == null) {
            to = LocalDateTime.now();
        }

        List<GPSLocationResponseDTO> history = trackingService.getLocationHistory(tripId, from, to)
                .stream()
                .map(GPSLocationResponseDTO::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(history, history.size() + " points"));
    }

    @GetMapping("/trips/{tripId}/status")
    public ResponseEntity<ApiResponse<TrackingStatusDTO>> getTrackingStatus(
            @PathVariable Long tripId) {
        TrackingStatusDTO status = trackingService.getTrackingStatus(tripId);
        return ResponseEntity.ok(ApiResponse.ok(status));
    }

    @GetMapping("/trips/{tripId}/geofence/status")
    public ResponseEntity<ApiResponse<List<GeofenceEventDTO>>> getGeofenceStatus(
            @PathVariable Long tripId) {
        List<GeofenceEventDTO> events = geofenceService.getGeofenceEvents(tripId);
        return ResponseEntity.ok(ApiResponse.ok(events));
    }
}
