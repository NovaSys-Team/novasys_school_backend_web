package com.novasys.school.driver.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.driver.dto.SubmitVerificationRequest;
import com.novasys.school.driver.dto.VerificationStatusResponse;
import com.novasys.school.driver.dto.VerificationStatusResponse.DocumentInfo;
import com.novasys.school.driver.entity.DocumentType;
import com.novasys.school.driver.exception.DriverException;
import com.novasys.school.driver.service.DriverVerificationService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/driver/verification")
public class DriverVerificationController {

    private final DriverVerificationService service;

    public DriverVerificationController(DriverVerificationService service) {
        this.service = service;
    }

    @PostMapping("/submit")
    public ResponseEntity<ApiResponse<VerificationStatusResponse>> submit(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody SubmitVerificationRequest request) {
        VerificationStatusResponse response = service.submitVerification(user.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Verification submitted."));
    }

    @PostMapping(path = "/documents/{type}", consumes = "multipart/form-data")
    public ResponseEntity<ApiResponse<DocumentInfo>> uploadDocument(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("type") String type,
            @RequestParam("file") MultipartFile file) {
        DocumentType documentType;
        try {
            documentType = DocumentType.valueOf(type);
        } catch (IllegalArgumentException ex) {
            throw new DriverException("Unknown document type: " + type, HttpStatus.BAD_REQUEST);
        }
        DocumentInfo info = service.uploadDocument(user.id(), documentType, file);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(info, "Document uploaded."));
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<VerificationStatusResponse>> status(
            @AuthenticationPrincipal AuthenticatedUser user) {
        VerificationStatusResponse response = service.getVerificationStatus(user.id());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
