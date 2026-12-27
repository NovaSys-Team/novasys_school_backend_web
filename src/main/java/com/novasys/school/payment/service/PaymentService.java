package com.novasys.school.payment.service;

import com.novasys.school.payment.dto.ReceiptResponse;
import com.novasys.school.payment.entity.Payment;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.PaymentMethod;
import com.novasys.school.payment.entity.enums.PaymentStatus;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.PaymentInvoiceRepository;
import com.novasys.school.payment.repository.PaymentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Pays an invoice and looks up receipts.
 *
 * <p><b>Every payment is simulated.</b> No real money moves and no card details
 * are collected or stored.
 *
 * <p>Two safety rules matter most here. The amount is always read from the
 * invoice, never from the request, so a client cannot choose what to pay. And
 * the invoice row is locked for the whole transaction, so two taps on Pay
 * cannot both succeed.
 */
@Service
public class PaymentService {

    /**
     * Used for a missing invoice AND for someone else's invoice, on purpose: a
     * parent must not be able to discover whether another parent's invoice exists.
     */
    static final String INVOICE_NOT_FOUND = "Invoice not found.";

    static final String ALREADY_PAID = "This invoice has already been paid.";
    static final String RECEIPT_NOT_FOUND = "Receipt not found.";
    static final String SIMULATED_DECLINE = "Simulated decline for testing.";

    private final PaymentRepository paymentRepository;
    private final PaymentInvoiceRepository paymentInvoiceRepository;

    public PaymentService(PaymentRepository paymentRepository,
                          PaymentInvoiceRepository paymentInvoiceRepository) {
        this.paymentRepository = paymentRepository;
        this.paymentInvoiceRepository = paymentInvoiceRepository;
    }

    /**
     * Pays one invoice in full.
     *
     * @param parentId       always from the verified token, never from the request
     * @param simulateFailure demo switch: true makes the simulated gateway decline
     * @throws PaymentException 404 if the invoice is missing or belongs to someone
     *                          else, 409 if it is already paid
     */
    @Transactional
    public Payment payInvoice(Long parentId, Long invoiceId,
                              PaymentMethod method, boolean simulateFailure) {

        // STEP 1 - load and LOCK the invoice row for this transaction.
        PaymentInvoice invoice = paymentInvoiceRepository.findByIdForUpdate(invoiceId)
                .orElseThrow(() -> new PaymentException(INVOICE_NOT_FOUND, HttpStatus.NOT_FOUND));

        // STEP 2 - the caller must own it. Same message as step 1, deliberately.
        if (!invoice.getParent().getId().equals(parentId)) {
            throw new PaymentException(INVOICE_NOT_FOUND, HttpStatus.NOT_FOUND);
        }

        // STEP 3 - refuse a second payment.
        if (invoice.getStatus() == InvoiceStatus.PAID
                || paymentRepository.existsByInvoiceIdAndStatus(invoiceId, PaymentStatus.CONFIRMED)) {
            throw new PaymentException(ALREADY_PAID, HttpStatus.CONFLICT);
        }

        // STEP 4 - the amount comes from the INVOICE, never from the request.
        BigDecimal amount = invoice.getTotalAmount().subtract(invoice.getAmountPaid());

        // STEP 5 - references shown on the receipt.
        String reference = invoice.getInvoiceNo() + "-" + System.currentTimeMillis();
        String receiptNumber = "R-" + reference;

        // STEP 6 - record the attempt and move the invoice to its new status.
        Payment.PaymentBuilder attempt = Payment.builder()
                .reference(reference)
                .receiptNumber(receiptNumber)
                .invoice(invoice)
                .parent(invoice.getParent())
                .method(method)
                .amount(amount)
                .simulated(true);

        Payment payment;
        if (simulateFailure) {
            payment = paymentRepository.save(attempt
                    .status(PaymentStatus.FAILED)
                    .paidAt(null)
                    .failureReason(SIMULATED_DECLINE)
                    .build());

            invoice.setStatus(InvoiceStatus.FAILED);
        } else {
            payment = paymentRepository.save(attempt
                    .status(PaymentStatus.CONFIRMED)
                    .paidAt(LocalDateTime.now())
                    .build());

            invoice.setAmountPaid(invoice.getTotalAmount());
            invoice.setStatus(InvoiceStatus.PAID);
        }

        paymentInvoiceRepository.save(invoice);
        return payment;
    }

    /**
     * Finds one confirmed payment of this parent's by its reference.
     *
     * @throws PaymentException 404 if there is no such receipt, it belongs to
     *                          another parent, or the payment was not confirmed
     */
    @Transactional(readOnly = true)
    public Payment findReceipt(Long parentId, String reference) {
        return paymentRepository.findByReference(reference)
                .filter(payment -> payment.getParent().getId().equals(parentId))
                .filter(payment -> payment.getStatus() == PaymentStatus.CONFIRMED)
                .orElseThrow(() -> new PaymentException(RECEIPT_NOT_FOUND, HttpStatus.NOT_FOUND));
    }

    /** Read the parent and invoice lines while their Hibernate session is open. */
    @Transactional(readOnly = true)
    public ReceiptResponse getReceipt(Long parentId, String reference) {
        return ReceiptResponse.from(findReceipt(parentId, reference));
    }
}
