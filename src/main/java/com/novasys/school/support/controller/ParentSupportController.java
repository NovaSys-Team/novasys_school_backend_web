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
 * Parent support API: complaints, service requests and payment problems.
 *
 * <p>The path MUST stay under {@code /api/parent} so that
 * {@code ParentApiSecurityConfig} protects it and requires a PARENT token. A path
 * such as {@code /api/support} would fall through to the open chain and would not
 * be protected at all.
 *
 * <p>The parent id always comes from the token, never from the request body.
 */
@RestController
@RequestMapping("/api/parent/support")
public class ParentSupportController {

    private final SupportTicketService supportTicketService;

    public ParentSupportController(SupportTicketService supportTicketService) {
        this.supportTicketService = supportTicketService;
    }

    /** Every ticket the logged-in parent raised, newest first. */
    @GetMapping("/tickets")
    public ResponseEntity<ApiResponse<List<TicketResponse>>> tickets(
            @AuthenticationPrincipal AuthenticatedUser parent) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.list(parent.id())));
    }

    /** One of the parent's own tickets, with its timeline. Anybody else's is a 404. */
    @GetMapping("/tickets/{id}")
    public ResponseEntity<ApiResponse<TicketResponse>> ticket(
            @AuthenticationPrincipal AuthenticatedUser parent,
            @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.get(parent.id(), id)));
    }

    /** Opens a ticket. A child may be attached only if it is this parent's own. */
    @PostMapping("/tickets")
    public ResponseEntity<ApiResponse<TicketResponse>> open(
            @AuthenticationPrincipal AuthenticatedUser parent,
            @Valid @RequestBody CreateTicketRequest request) {

        return ResponseEntity.ok(ApiResponse.ok(
                supportTicketService.open(parent.id(), TicketRaiser.PARENT, request)));
    }

    /** Adds one message to a ticket the parent owns. */
    @PostMapping("/tickets/{id}/messages")
    public ResponseEntity<ApiResponse<TicketMessageResponse>> addMessage(
            @AuthenticationPrincipal AuthenticatedUser parent,
            @PathVariable Long id,
            @Valid @RequestBody AddMessageRequest request) {

        return ResponseEntity.ok(ApiResponse.ok(
                supportTicketService.addMessage(parent.id(), TicketRaiser.PARENT, id, request)));
    }
}
