package com.novasys.school.payment.entity;

import com.novasys.school.entity.Driver;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * The monthly price per kilometre set by one driver, as entered on the driver
 * app's pricing screen ("Your price per km (home -> school, monthly)").
 *
 * <p>Owned by the Payment module. A driver may change their price, so each
 * change is stored as a new row with its own {@code effectiveFrom} date and the
 * previous row is marked inactive. Old invoices keep the price that applied
 * when the child was assigned, because the rate is copied onto the invoice
 * line.
 */
@Entity
@Table(
    name = "driver_pricing",
    indexes = {
        @Index(name = "idx_driver_pricing_driver_active", columnList = "driver_id, is_active")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DriverPricing {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private Driver driver;

    /** Monthly fee in LKR for each kilometre from home to school. */
    @Column(name = "price_per_km", nullable = false, precision = 12, scale = 2)
    private BigDecimal pricePerKm;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
