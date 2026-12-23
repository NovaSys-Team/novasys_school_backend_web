package com.novasys.school.payment.entity;

import com.novasys.school.entity.Driver;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * A record that a driver nudged a parent about an unpaid invoice.
 *
 * <p>The driver app allows only one reminder per invoice, which the unique
 * constraint on (invoice, driver) enforces in the database as well as in code.
 */
@Entity
@Table(
    name = "payment_reminders",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_payment_reminders_invoice_driver",
            columnNames = {"invoice_id", "sent_by_driver_id"}
        )
    },
    indexes = {
        @Index(name = "idx_payment_reminders_invoice", columnList = "invoice_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentReminder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private PaymentInvoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sent_by_driver_id", nullable = false)
    private Driver sentByDriver;

    @CreationTimestamp
    @Column(name = "sent_at", nullable = false, updatable = false)
    private LocalDateTime sentAt;
}
