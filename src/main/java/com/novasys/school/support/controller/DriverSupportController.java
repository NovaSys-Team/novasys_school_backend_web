package com.novasys.school.support.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.support.dto.AddMessageRequest;
import com.novasys.school.support.dto.CreateTicketRequest;
import com.novasys.school.support.dto.TicketMessageResponse;
import com.novasys.school.support.dto.TicketResponse;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.service.SupportTicketService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Driver support API: complaints, service requests and payout problems.
 *
 * <p>The path MUST stay under {@code /api/driver} so that
 * {@code DriverApiSecurityConfig} protects it and requires a DRIVER token.
 *
 * <p>The driver id always comes from the token, never from the request body. The
 * four endpoints are the parent's four, calling the same service with
 * {@link TicketRaiser#DRIVER}; nothing about support is written twice.
 */
@RestController
@RequestMapping("/api/driver/support")
public class DriverSupportController {

    private final SupportTicketService supportTicketService;

    public DriverSupportController(SupportTicketService supportTicketService) {
        this.supportTicketService = supportTicketService;
    }

    /** Every ticket the logged-in driver raised, newest first. */
    @GetMapping("/tickets")
    public ResponseEntity<ApiResponse<List<TicketResponse>>> tickets(
            @AuthenticationPrincipal AuthenticatedUser driver) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.list(driver.id())));
    }

    /** One of the driver's own tickets, with its timeline. Anybody else's is a 404. */
    @GetMapping("/tickets/{id}")
    public ResponseEntity<ApiResponse<TicketResponse>> ticket(
            @AuthenticationPrincipal AuthenticatedUser driver,
            @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.get(driver.id(), id)));
    }

    /** Opens a ticket. */
    @PostMapping("/tickets")
    public ResponseEntity<ApiResponse<TicketResponse>> open(
            @AuthenticationPrincipal AuthenticatedUser driver,
            @Valid @RequestBody CreateTicketRequest request) {

        return ResponseEntity.ok(ApiResponse.ok(
                supportTicketService.open(driver.id(), TicketRaiser.DRIVER, request)));
    }

    /** Adds one message to a ticket the driver owns. */
    @PostMapping("/tickets/{id}/messages")
    public ResponseEntity<ApiResponse<TicketMessageResponse>> addMessage(
            @AuthenticationPrincipal AuthenticatedUser driver,
            @PathVariable Long id,
            @Valid @RequestBody AddMessageRequest request) {

        return ResponseEntity.ok(ApiResponse.ok(
                supportTicketService.addMessage(driver.id(), TicketRaiser.DRIVER, id, request)));
    }
}
