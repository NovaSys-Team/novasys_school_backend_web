package com.novasys.school.payment.entity;

import com.novasys.school.entity.Driver;
import com.novasys.school.payment.entity.enums.SettlementStatus;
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

/**
 * One month's payout to one driver.
 *
 * <p>NovaSys collects from parents and settles with drivers monthly. The figures
 * are a snapshot of what was actually collected in {@code settlementMonth}, taken
 * when the draft is first built, so an approved settlement never changes under
 * the driver's feet.
 *
 * <p>There can only ever be one settlement per driver per month.
 */
@Entity
@Table(
    name = "driver_settlements",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_driver_settlements_driver_month",
            columnNames = {"driver_id", "settlement_month"}
        )
    },
    indexes = {
        @Index(name = "idx_driver_settlements_driver_month", columnList = "driver_id, settlement_month"),
        @Index(name = "idx_driver_settlements_status", columnList = "status")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DriverSettlement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Shown in the driver app, e.g. "PO-202610". */
    @Column(name = "settlement_code", nullable = false, unique = true, length = 32)
    private String settlementCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private Driver driver;

    /** First day of the month the money was earned in, e.g. 2026-10-01. */
    @Column(name = "settlement_month", nullable = false)
    private LocalDate settlementMonth;

    /** When the driver is paid: the 5th of the following month. */
    @Column(name = "settlement_date", nullable = false)
    private LocalDate settlementDate;

    /** What parents actually paid. Unpaid invoices are not included. */
    @Column(name = "gross_earnings", nullable = false, precision = 12, scale = 2)
    private BigDecimal grossEarnings;

    /** The NovaSys service fee, as a percentage. 5.00 today. */
    @Column(name = "fee_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal feePercent;

    @Column(name = "fee_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal feeAmount;

    /** What the driver receives: gross minus the fee. */
    @Column(name = "net_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal netAmount;

    @Column(name = "paid_count", nullable = false)
    private int paidCount;

    @Column(name = "unpaid_count", nullable = false)
    private int unpaidCount;

    /** Still owed by parents for this month. Not part of the payout. */
    @Column(name = "unpaid_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal unpaidAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    @Builder.Default
    private SettlementStatus status = SettlementStatus.DRAFT;

    /** Free text from an admin, e.g. why a payout failed. */
    @Column(length = 255)
    private String note;

    /**
     * The account this payout goes into, as it stood when the settlement was
     * built. Once the settlement leaves DRAFT it keeps that account, so a
     * driver changing their bank details later never rewrites where money that
     * has already been paid actually went.
     *
     * <p>Null when the driver had no account on file at the time.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bank_account_id")
    private DriverBankAccount bankAccount;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
