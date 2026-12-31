package com.novasys.school.driver.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.driver.dto.SubmitVerificationRequest;
import com.novasys.school.driver.dto.VerificationStatusResponse;
import com.novasys.school.driver.dto.VerificationStatusResponse.DocumentInfo;
import com.novasys.school.driver.entity.DocumentType;
import com.novasys.school.driver.exception.DriverException;
import com.novasys.school.driver.service.DriverVerificationService;
import com.novasys.school.driver.service.DriverVerificationService.StoredDocument;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
        DocumentInfo info = service.uploadDocument(user.id(), parseType(type), file);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(info, "Document uploaded."));
    }

    /**
     * Serves one of the signed-in driver's own documents. These used to be
     * static files under /uploads, which anyone could open without signing in.
     * This sits on the driver JWT chain, and the service resolves the driver
     * from the token, so a driver can only ever fetch their own file.
     */
    @GetMapping("/documents/{type}/file")
    public ResponseEntity<Resource> documentFile(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("type") String type) {
        DocumentType documentType = parseType(type);
        StoredDocument stored = service.readOwnDocument(user.id(), documentType);
        MediaType mediaType = stored.contentType() == null
                ? MediaType.APPLICATION_OCTET_STREAM
                : MediaType.parseMediaType(stored.contentType());
        return ResponseEntity.ok()
                .contentType(mediaType)
                // inline, so the app can show it; the name is the driver's own.
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline()
                                .filename(stored.originalFileName())
                                .build()
                                .toString())
                .body(new FileSystemResource(stored.file()));
    }

    private static DocumentType parseType(String type) {
        try {
            return DocumentType.valueOf(type);
        } catch (IllegalArgumentException ex) {
            throw new DriverException("Unknown document type: " + type, HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<VerificationStatusResponse>> status(
            @AuthenticationPrincipal AuthenticatedUser user) {
        VerificationStatusResponse response = service.getVerificationStatus(user.id());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
