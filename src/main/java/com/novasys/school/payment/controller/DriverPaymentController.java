package com.novasys.school.payment.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.payment.dto.DriverBankAccountResponse;
import com.novasys.school.payment.dto.DriverPricingResponse;
import com.novasys.school.payment.dto.UpdateBankAccountRequest;
import com.novasys.school.payment.dto.UpdatePricingRequest;
import com.novasys.school.payment.service.DriverAccountService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Driver payment API: the driver's own payout account and price per kilometre.
 *
 * <p>The path MUST stay under {@code /api/driver} so that
 * {@code DriverApiSecurityConfig} protects it and requires a DRIVER token.
 *
 * <p>The driver's id always comes from the token, never from the request.
 */
@RestController
@RequestMapping("/api/driver/payments")
public class DriverPaymentController {

    private final DriverAccountService driverAccountService;

    public DriverPaymentController(DriverAccountService driverAccountService) {
        this.driverAccountService = driverAccountService;
    }

    /** Where this driver is paid. Only the masked account number is returned. */
    @GetMapping("/bank-account")
    public ResponseEntity<ApiResponse<DriverBankAccountResponse>> bankAccount(
            @AuthenticationPrincipal AuthenticatedUser driver) {
        return ResponseEntity.ok(ApiResponse.ok(driverAccountService.getBankAccount(driver.id())));
    }

    /** Saves new bank details. Only the last four digits of the number are kept. */
    @PutMapping("/bank-account")
    public ResponseEntity<ApiResponse<DriverBankAccountResponse>> updateBankAccount(
            @AuthenticationPrincipal AuthenticatedUser driver,
            @Valid @RequestBody UpdateBankAccountRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverAccountService.updateBankAccount(driver.id(), request)));
    }

    /** What this driver charges per kilometre. */
    @GetMapping("/pricing")
    public ResponseEntity<ApiResponse<DriverPricingResponse>> pricing(
            @AuthenticationPrincipal AuthenticatedUser driver) {
        return ResponseEntity.ok(ApiResponse.ok(driverAccountService.getPricing(driver.id())));
    }

    /** Sets a new price per kilometre. The previous one is kept as history. */
    @PutMapping("/pricing")
    public ResponseEntity<ApiResponse<DriverPricingResponse>> updatePricing(
            @AuthenticationPrincipal AuthenticatedUser driver,
            @Valid @RequestBody UpdatePricingRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverAccountService.updatePricing(driver.id(), request)));
    }
}
