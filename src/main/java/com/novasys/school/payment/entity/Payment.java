package com.novasys.school.payment.entity;

import com.novasys.school.entity.User;
import com.novasys.school.payment.entity.enums.PaymentMethod;
import com.novasys.school.payment.entity.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One attempt by a parent to pay one invoice.
 *
 * <p><b>Every payment here is simulated.</b> No real money moves and no card
 * details are collected or stored. {@code simulated} is always true for now and
 * exists so a demo payment can never be mistaken for a real one.
 *
 * <p>A failed attempt leaves a row behind and the parent may try again, so one
 * invoice can have several payment rows. Only one of them may ever be
 * CONFIRMED; that rule is enforced in the payment service.
 */
@Entity
@Table(
    name = "payments",
    indexes = {
        @Index(name = "idx_payments_invoice", columnList = "invoice_id"),
        @Index(name = "idx_payments_parent_paid_at", columnList = "parent_id, paid_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Transaction reference shown on the receipt. */
    @Column(nullable = false, unique = true, length = 64)
    private String reference;

    /** Receipt number shown to the parent, "R-" followed by the reference. */
    @Column(name = "receipt_number", nullable = false, unique = true, length = 72)
    private String receiptNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private PaymentInvoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parent_id", nullable = false)
    private User parent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PaymentStatus status;

    /** Amount in LKR. Always taken from the invoice, never from the request. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    /** Why a FAILED attempt was declined. Null for every other status. */
    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    /** True for a demo payment. No real gateway is connected. */
    @Column(nullable = false)
    @Builder.Default
    private boolean simulated = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
