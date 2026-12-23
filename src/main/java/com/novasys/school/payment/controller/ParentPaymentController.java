package com.novasys.school.payment.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.payment.dto.InvoiceResponse;
import com.novasys.school.payment.dto.PayRequest;
import com.novasys.school.payment.dto.PaymentResponse;
import com.novasys.school.payment.dto.PaymentSummaryResponse;
import com.novasys.school.payment.dto.ReceiptResponse;
import com.novasys.school.payment.service.ParentPaymentQueryService;
import com.novasys.school.payment.service.PaymentService;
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
 * Parent payment API.
 *
 * <p>The path MUST stay under {@code /api/parent} so that
 * {@code ParentApiSecurityConfig} protects it and requires a PARENT token. A
 * path such as {@code /api/payments} would fall through to the open chain and
 * would not be protected at all.
 *
 * <p>The parent id always comes from the token, never from the request.
 */
@RestController
@RequestMapping("/api/parent/payments")
public class ParentPaymentController {

    private final ParentPaymentQueryService parentPaymentQueryService;
    private final PaymentService paymentService;

    public ParentPaymentController(ParentPaymentQueryService parentPaymentQueryService,
                                   PaymentService paymentService) {
        this.parentPaymentQueryService = parentPaymentQueryService;
        this.paymentService = paymentService;
    }

    /** Total owed, the next invoice to pay, and its due date. */
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<PaymentSummaryResponse>> summary(
            @AuthenticationPrincipal AuthenticatedUser parent) {
        return ResponseEntity.ok(ApiResponse.ok(parentPaymentQueryService.getSummary(parent.id())));
    }

    /** Every invoice of the logged-in parent, newest month first. */
    @GetMapping("/invoices")
    public ResponseEntity<ApiResponse<List<InvoiceResponse>>> invoices(
            @AuthenticationPrincipal AuthenticatedUser parent) {
        return ResponseEntity.ok(ApiResponse.ok(parentPaymentQueryService.getInvoices(parent.id())));
    }

    /** Confirmed payments of the logged-in parent, newest first. */
    @GetMapping("/history")
    public ResponseEntity<ApiResponse<List<PaymentResponse>>> history(
            @AuthenticationPrincipal AuthenticatedUser parent) {
        return ResponseEntity.ok(ApiResponse.ok(parentPaymentQueryService.getHistory(parent.id())));
    }

    /** Pays one invoice in full. The amount is taken from the invoice, not the body. */
    @PostMapping("/{invoiceId}/pay")
    public ResponseEntity<ApiResponse<PaymentResponse>> pay(
            @AuthenticationPrincipal AuthenticatedUser parent,
            @PathVariable Long invoiceId,
            @Valid @RequestBody PayRequest request) {

        return ResponseEntity.ok(ApiResponse.ok(PaymentResponse.from(
                paymentService.payInvoice(parent.id(), invoiceId,
                        request.method(), request.simulateFailure()))));
    }

    /** One of the parent's own receipts, by payment reference. */
    @GetMapping("/receipts/{reference}")
    public ResponseEntity<ApiResponse<ReceiptResponse>> receipt(
            @AuthenticationPrincipal AuthenticatedUser parent,
            @PathVariable String reference) {

        return ResponseEntity.ok(ApiResponse.ok(ReceiptResponse.from(
                paymentService.findReceipt(parent.id(), reference))));
    }
}
