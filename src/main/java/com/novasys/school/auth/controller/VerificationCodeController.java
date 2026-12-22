package com.novasys.school.auth.controller;

import com.novasys.school.auth.dto.SendCodeRequest;
import com.novasys.school.auth.dto.VerifyCodeRequest;
import com.novasys.school.auth.service.EmailVerificationService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Email verification codes: POST /api/auth/send-code and POST /api/auth/verify-code. */
@RestController
@RequestMapping("/api/auth")
public class VerificationCodeController {

    static final String CODE_SENT =
            "If this email address can receive mail, a 6-digit code has been sent to it. It is valid for 10 minutes.";
    static final String EMAIL_VERIFIED = "Email verified";

    private final EmailVerificationService verificationService;

    public VerificationCodeController(EmailVerificationService verificationService) {
        this.verificationService = verificationService;
    }

    /** Always answers with the same success reply, whatever the email (see EmailVerificationService). */
    @PostMapping("/send-code")
    public ResponseEntity<ApiResponse<Void>> sendCode(@Valid @RequestBody SendCodeRequest request) {
        verificationService.sendCode(request.getEmail());
        return ResponseEntity.ok(ApiResponse.ok(null, CODE_SENT));
    }

    @PostMapping("/verify-code")
    public ResponseEntity<ApiResponse<Void>> verifyCode(@Valid @RequestBody VerifyCodeRequest request) {
        verificationService.verifyCode(request.getEmail(), request.getCode());
        return ResponseEntity.ok(ApiResponse.ok(null, EMAIL_VERIFIED));
    }
}
