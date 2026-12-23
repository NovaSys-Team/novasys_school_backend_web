package com.novasys.school.payment.entity;

import com.novasys.school.entity.Driver;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Where a driver's monthly payout is sent.
 *
 * <p>Owned by the Payment module. A driver may change their bank details, so the
 * old row is marked inactive rather than deleted.
 */
@Entity
@Table(
    name = "driver_bank_accounts",
    indexes = {
        @Index(name = "idx_driver_bank_accounts_driver_active", columnList = "driver_id, is_active")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DriverBankAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private Driver driver;

    @Column(name = "bank_name", nullable = false, length = 120)
    private String bankName;

    @Column(name = "account_holder", nullable = false, length = 160)
    private String accountHolder;

    /** ONLY the last four digits are ever stored. The full account
        number is never saved, logged or returned. */
    @Column(name = "account_last_four", nullable = false, length = 4)
    private String accountLastFour;

    @Column(nullable = false, length = 120)
    private String branch;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
