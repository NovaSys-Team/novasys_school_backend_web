package com.novasys.school.controller.web.admin;

import com.novasys.school.payment.dto.AdminPayments;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.service.AdminPaymentService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.YearMonth;

@Controller
public class AdminPaymentsController {
    private final AdminPaymentService service;

    public AdminPaymentsController(AdminPaymentService service) {
        this.service = service;
    }

    @GetMapping("/admin/payments")
    public String payments(@RequestParam(required = false) @DateTimeFormat(pattern = "uuuu-MM") YearMonth month,
                           @RequestParam(required = false) InvoiceStatus status,
                           @RequestParam(required = false) String query, Model model) {
        YearMonth period = month == null ? YearMonth.now() : month;
        var settlements = service.listSettlements(period);
        model.addAttribute("activePage", "payments");
        model.addAttribute("pageTitle", "Payments");
        model.addAttribute("pageSubtitle", "Parents pay NovaSys · NovaSys settles drivers monthly");
        model.addAttribute("hideHeaderActions", true);
        model.addAttribute("pageEyebrow", "DEMO GATEWAY · no real money");
        model.addAttribute("payments", new AdminPayments(period, service.getOverview(period),
                service.listInvoices(period, status, query), settlements));
        return "admin/payments";
    }

    @PostMapping("/admin/payments/settlements/{code}/approve")
    public String approve(@PathVariable String code) {
        service.approveSettlement(code);
        return "redirect:/admin/payments";
    }

    @ExceptionHandler(PaymentException.class)
    public ResponseEntity<String> paymentError(PaymentException error) {
        return ResponseEntity.status(error.getStatus()).body(error.getMessage());
    }
}
