package com.novasys.school.payment.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A record that an admin nudged a parent about an unpaid invoice.
 *
 * <p><b>Why there are two reminder tables.</b> {@link PaymentReminder} is for
 * reminders a DRIVER sent: its {@code sent_by_driver_id} is NOT NULL and its
 * unique key is {@code (invoice_id, sent_by_driver_id)}, which means "one
 * reminder per invoice per driver, ever". Neither fits an admin-sent reminder:
 * an admin has no driver row, and the admin rule is one reminder per invoice
 * per DAY. Relaxing NOT NULL on that column was not an option either, because
 * {@code ddl-auto=update} cannot relax NOT NULL on an existing column, so the
 * change would pass on H2 and fail at runtime on PostgreSQL. So admin-sent
 * reminders live here and {@code payment_reminders} is left exactly as it was.
 *
 * <p>TODO: nothing is actually delivered to the parent yet. There is no
 * notification module, so this row is only a record that an admin asked for a
 * reminder. Hook the real delivery (push, SMS or email) in here when the
 * notification module exists.
 */
@Entity
@Table(
    name = "payment_admin_reminders",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_payment_admin_reminders_invoice_day",
            columnNames = {"invoice_id", "sent_on"}
        )
    },
    indexes = {
        @Index(name = "idx_payment_admin_reminders_invoice", columnList = "invoice_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminPaymentReminder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private PaymentInvoice invoice;

    /**
     * Who asked for it. The admin pages are form login, so the principal is the
     * admin's email, not a user id — stored as text on purpose, so this table
     * holds no foreign key into the shared {@code users} table.
     */
    @Column(name = "sent_by_admin", nullable = false, length = 160)
    private String sentByAdmin;

    /**
     * The day the reminder was recorded. Part of the unique key, so the same
     * invoice cannot be reminded twice in one day.
     */
    @Column(name = "sent_on", nullable = false)
    private LocalDate sentOn;

    @CreationTimestamp
    @Column(name = "sent_at", nullable = false, updatable = false)
    private LocalDateTime sentAt;
}
