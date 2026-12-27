package com.novasys.school.payment.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.payment.dto.DriverBankAccountResponse;
import com.novasys.school.payment.dto.DriverMonthSummaryResponse;
import com.novasys.school.payment.dto.DriverPricingResponse;
import com.novasys.school.payment.dto.DriverSettlementResponse;
import com.novasys.school.payment.dto.DriverStudentPaymentResponse;
import com.novasys.school.payment.dto.UpdateBankAccountRequest;
import com.novasys.school.payment.dto.UpdatePricingRequest;
import com.novasys.school.payment.entity.enums.StudentPaymentFilter;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.service.DriverAccountService;
import com.novasys.school.payment.service.DriverEarningsService;
import com.novasys.school.payment.service.SettlementService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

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

    static final String BAD_MONTH = "Month must look like 2026-10.";

    private final DriverAccountService driverAccountService;
    private final DriverEarningsService driverEarningsService;
    private final SettlementService settlementService;

    public DriverPaymentController(DriverAccountService driverAccountService,
                                   DriverEarningsService driverEarningsService,
                                   SettlementService settlementService) {
        this.driverAccountService = driverAccountService;
        this.driverEarningsService = driverEarningsService;
        this.settlementService = settlementService;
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

    // ---------- earnings, students and settlements ----------

    /** Earnings, fee and net for one month. Defaults to the current month. */
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<DriverMonthSummaryResponse>> summary(
            @AuthenticationPrincipal AuthenticatedUser driver,
            @RequestParam(required = false) String month) {

        return ResponseEntity.ok(ApiResponse.ok(
                driverEarningsService.getMonthSummary(driver.id(), parseMonth(month))));
    }

    /** One row per child, optionally searched by name or narrowed by status. */
    @GetMapping("/students")
    public ResponseEntity<ApiResponse<List<DriverStudentPaymentResponse>>> students(
            @AuthenticationPrincipal AuthenticatedUser driver,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) StudentPaymentFilter status) {

        return ResponseEntity.ok(ApiResponse.ok(
                driverEarningsService.getStudents(driver.id(), parseMonth(month), query, status)));
    }

    /** Records that this driver reminded a parent about an unpaid invoice. */
    @PostMapping("/students/{invoiceLineId}/reminder")
    public ResponseEntity<ApiResponse<Void>> sendReminder(
            @AuthenticationPrincipal AuthenticatedUser driver,
            @PathVariable Long invoiceLineId) {

        settlementService.sendReminder(driver.id(), invoiceLineId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Reminder sent."));
    }

    /** This month's payout, building the draft if it does not exist yet. */
    @GetMapping("/settlements")
    public ResponseEntity<ApiResponse<DriverSettlementResponse>> settlement(
            @AuthenticationPrincipal AuthenticatedUser driver,
            @RequestParam(required = false) String month) {

        return ResponseEntity.ok(ApiResponse.ok(DriverSettlementResponse.from(
                settlementService.getOrCreateDraft(driver.id(), parseMonth(month)))));
    }

    /** Payouts from months already gone by, newest first. */
    @GetMapping("/settlements/history")
    public ResponseEntity<ApiResponse<List<DriverSettlementResponse>>> settlementHistory(
            @AuthenticationPrincipal AuthenticatedUser driver) {

        return ResponseEntity.ok(ApiResponse.ok(settlementService.getHistory(driver.id()).stream()
                .map(DriverSettlementResponse::from)
                .toList()));
    }

    /**
     * Reads the {@code month} parameter, which looks like {@code 2026-10}.
     * Missing or blank means the month we are in now.
     */
    private static YearMonth parseMonth(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.now();
        }
        try {
            return YearMonth.parse(month.trim());
        } catch (DateTimeParseException notAMonth) {
            throw new PaymentException(BAD_MONTH, HttpStatus.BAD_REQUEST);
        }
    }
}
