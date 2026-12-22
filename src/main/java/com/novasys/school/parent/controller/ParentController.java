package com.novasys.school.parent.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.parent.dto.ParentProfileResponse;
import com.novasys.school.parent.service.ParentService;
import com.novasys.school.tracking.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Parent mobile API. Every endpoint here needs a PARENT login token (see ParentApiSecurityConfig). */
@RestController
@RequestMapping("/api/parent")
public class ParentController {

    private final ParentService parentService;

    public ParentController(ParentService parentService) {
        this.parentService = parentService;
    }

    /** The logged-in parent's own profile. The id comes from the token, never from the request. */
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<ParentProfileResponse>> me(@AuthenticationPrincipal AuthenticatedUser parent) {
        return ResponseEntity.ok(ApiResponse.ok(parentService.getProfile(parent.id())));
    }
}
