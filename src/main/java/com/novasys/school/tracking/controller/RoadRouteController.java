package com.novasys.school.tracking.controller;

import com.novasys.school.tracking.dto.ApiResponse;
import com.novasys.school.tracking.routing.RoadRoute;
import com.novasys.school.tracking.routing.RoadRouteRequest;
import com.novasys.school.tracking.routing.RoadRouteService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The way by road between two places the caller already has, such as a home and a school. It saves
 * nothing and reveals nothing about anyone else, so any signed-in user may ask.
 */
@RestController
@RequestMapping("/api/tracking/road-route")
public class RoadRouteController {

    private final RoadRouteService service;

    public RoadRouteController(RoadRouteService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RoadRoute>> findRoute(@Valid @RequestBody RoadRouteRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.findRoute(request)));
    }
}
