package com.novasys.school.auth.controller;

import com.novasys.school.auth.dto.ForgotPasswordRequest;
import com.novasys.school.auth.dto.ResetPasswordRequest;
import com.novasys.school.auth.service.PasswordResetService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Forgot password: POST /api/auth/forgot-password and POST /api/auth/reset-password. */
@RestController
@RequestMapping("/api/auth")
public class PasswordResetController {

    static final String RESET_CODE_SENT = "If an account exists for this email address, a 6-digit password "
            + "reset code has been sent to it. It is valid for 15 minutes.";
    static final String PASSWORD_CHANGED = "Your password has been changed. You can now sign in with it.";

    private final PasswordResetService passwordResetService;

    public PasswordResetController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    /** Always the same success reply, whether or not the email has an account. */
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.sendResetCode(request.getEmail());
        return ResponseEntity.ok(ApiResponse.ok(null, RESET_CODE_SENT));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request.getEmail(), request.getCode(), request.getNewPassword());
        return ResponseEntity.ok(ApiResponse.ok(null, PASSWORD_CHANGED));
    }
}
