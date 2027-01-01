package com.novasys.school.tracking.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.tracking.dto.ApiResponse;
import com.novasys.school.tracking.dto.ChildTripResponse;
import com.novasys.school.tracking.service.ChildTripService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tracking/my-trips")
public class ChildTripController {

    private final ChildTripService service;

    public ChildTripController(ChildTripService service) {
        this.service = service;
    }

    /** The signed-in parent's children who are on a running trip. Empty when none are. */
    @GetMapping
    public ResponseEntity<ApiResponse<List<ChildTripResponse>>> myRunningTrips(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok(service.runningTripsOf(user.id())));
    }
}
