package com.novasys.school.payment.entity;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.payment.entity.enums.TripOption;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * One child's share of a parent's monthly invoice, e.g.
 * "Sanuli . Ruwan J. . both trips    8,500.00".
 *
 * <p>The distance, the price per km and the trip option are COPIED here when
 * the line is created, and never read live afterwards. A driver is allowed to
 * change their price, and old invoices must not change when they do.
 *
 * <p>This is also where driver earnings come from: a driver's earnings for a
 * month are the sum of the lines naming them whose invoice has been paid.
 */
@Entity
@Table(
    name = "payment_invoice_lines",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_payment_invoice_lines_invoice_student",
            columnNames = {"invoice_id", "student_id"}
        )
    },
    indexes = {
        @Index(name = "idx_payment_invoice_lines_invoice", columnList = "invoice_id"),
        @Index(name = "idx_payment_invoice_lines_driver", columnList = "driver_id"),
        @Index(name = "idx_payment_invoice_lines_student", columnList = "student_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentInvoiceLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private PaymentInvoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    /** The driver who earns this line. Found through the student's active route stop. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private Driver driver;

    @Enumerated(EnumType.STRING)
    @Column(name = "trip_option", nullable = false, length = 16)
    private TripOption tripOption;

    /** Straight-line home-to-school distance in km, as measured when this line was made. */
    @Column(name = "distance_km", nullable = false, precision = 8, scale = 2)
    private BigDecimal distanceKm;

    /** The driver's price per km at the time this line was made. */
    @Column(name = "rate_per_km", nullable = false, precision = 12, scale = 2)
    private BigDecimal ratePerKm;

    /** distanceKm x ratePerKm x tripOption factor, rounded to whole rupees. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;
}
