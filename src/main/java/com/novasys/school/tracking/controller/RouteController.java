package com.novasys.school.tracking.controller;

import com.novasys.school.tracking.dto.ApiResponse;
import com.novasys.school.tracking.dto.RouteDTO;
import com.novasys.school.tracking.dto.RouteStopDTO;
import com.novasys.school.tracking.entity.enums.StopType;
import com.novasys.school.tracking.service.RouteService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tracking/routes")
public class RouteController {

    private final RouteService routeService;

    public RouteController(RouteService routeService) {
        this.routeService = routeService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RouteDTO>> createRoute(
            @RequestParam Long driverId,
            @RequestParam Long vehicleId,
            @RequestParam String routeName,
            @RequestParam String school,
            @RequestParam double schoolLatitude,
            @RequestParam double schoolLongitude) {
        RouteDTO route = routeService.createRoute(driverId, vehicleId, routeName,
                school, schoolLatitude, schoolLongitude);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(route, "Route created"));
    }

    @GetMapping("/{routeId}")
    public ResponseEntity<ApiResponse<RouteDTO>> getRoute(@PathVariable Long routeId) {
        RouteDTO route = routeService.getRouteById(routeId);
        return ResponseEntity.ok(ApiResponse.ok(route));
    }

    @GetMapping("/driver/{driverId}")
    public ResponseEntity<ApiResponse<RouteDTO>> getRouteByDriver(
            @PathVariable Long driverId) {
        RouteDTO route = routeService.getRouteByDriver(driverId);
        return ResponseEntity.ok(ApiResponse.ok(route));
    }

    @PostMapping("/{routeId}/stops")
    public ResponseEntity<ApiResponse<RouteStopDTO>> addStop(
            @PathVariable Long routeId,
            @RequestParam Long studentId,
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam String address,
            @RequestParam StopType stopType,
            @RequestParam int stopOrder) {
        RouteStopDTO stop = routeService.addStopToRoute(routeId, studentId,
                latitude, longitude, address, stopType, stopOrder);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(stop, "Stop added"));
    }

    @GetMapping("/{routeId}/stops")
    public ResponseEntity<ApiResponse<List<RouteStopDTO>>> getStops(
            @PathVariable Long routeId) {
        List<RouteStopDTO> stops = routeService.getRouteStops(routeId);
        return ResponseEntity.ok(ApiResponse.ok(stops));
    }

    @PutMapping("/{routeId}/stops/reorder")
    public ResponseEntity<ApiResponse<RouteDTO>> reorderStops(
            @PathVariable Long routeId,
            @RequestBody List<Long> stopIdsInOrder) {
        RouteDTO route = routeService.updateStopOrder(routeId, stopIdsInOrder);
        return ResponseEntity.ok(ApiResponse.ok(route, "Stops reordered"));
    }

    @DeleteMapping("/stops/{routeStopId}")
    public ResponseEntity<ApiResponse<Void>> removeStop(
            @PathVariable Long routeStopId) {
        routeService.removeStopFromRoute(routeStopId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Stop removed"));
    }

    @PutMapping("/{routeId}/build")
    public ResponseEntity<ApiResponse<RouteDTO>> buildRoute(
            @PathVariable Long routeId) {
        RouteDTO route = routeService.buildRouteFromAssignments(routeId);
        return ResponseEntity.ok(ApiResponse.ok(route, "Route built"));
    }

    @DeleteMapping("/{routeId}")
    public ResponseEntity<ApiResponse<Void>> deactivateRoute(
            @PathVariable Long routeId) {
        routeService.deactivateRoute(routeId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Route deactivated"));
    }
}
