package com.novasys.school.payment.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * One paid invoice line that went into a driver's settlement.
 *
 * <p>This is the audit trail: it records exactly which parent payments a payout
 * was made up of, so a driver can always be shown why they were paid what they
 * were paid.
 */
@Entity
@Table(
    name = "driver_settlement_lines",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_driver_settlement_lines_settlement_invoice_line",
            columnNames = {"settlement_id", "invoice_line_id"}
        )
    },
    indexes = {
        @Index(name = "idx_driver_settlement_lines_settlement", columnList = "settlement_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DriverSettlementLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "settlement_id", nullable = false)
    private DriverSettlement settlement;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_line_id", nullable = false)
    private PaymentInvoiceLine invoiceLine;

    /** Copied from the invoice line, so the payout total can never drift. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;
}
