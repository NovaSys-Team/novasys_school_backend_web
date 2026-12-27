package com.novasys.school.payment.entity;

import com.novasys.school.entity.User;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * One month's transport bill for one parent.
 *
 * <p>An invoice belongs to a PARENT, not to a child. A parent with two children
 * gets ONE invoice with two lines, exactly as the parent app shows it:
 * "Invoice INV-2026-10-0418 ... October 2026 total LKR 17,000.00" with a line
 * per child. There can only ever be one invoice per parent per billing month.
 */
@Entity
@Table(
    name = "payment_invoices",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_payment_invoices_parent_month",
            columnNames = {"parent_id", "billing_month"}
        )
    },
    indexes = {
        @Index(name = "idx_payment_invoices_parent_month", columnList = "parent_id, billing_month"),
        @Index(name = "idx_payment_invoices_status_due", columnList = "status, due_date")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentInvoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Human-readable number shown in both apps, e.g. "INV-2026-10-0418". */
    @Column(name = "invoice_no", nullable = false, unique = true, length = 32)
    private String invoiceNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parent_id", nullable = false)
    private User parent;

    /** Always the first day of the month being billed, e.g. 2026-10-01. */
    @Column(name = "billing_month", nullable = false)
    private LocalDate billingMonth;

    /** Sum of every line on this invoice, in LKR. Always calculated on the server. */
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    /** How much has actually been received, in LKR. Zero until a payment is confirmed. */
    @Column(name = "amount_paid", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal amountPaid = BigDecimal.ZERO;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    @Builder.Default
    private InvoiceStatus status = InvoiceStatus.PENDING;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<PaymentInvoiceLine> lines = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** Adds a line and keeps both sides of the relationship in step. */
    public void addLine(PaymentInvoiceLine line) {
        lines.add(line);
        line.setInvoice(this);
    }
}
