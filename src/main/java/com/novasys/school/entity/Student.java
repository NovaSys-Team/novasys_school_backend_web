package com.novasys.school.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Child enrolled in the transport service.
 *
 * <p>Owned by the parent / student module. Other modules read it and must keep working,
 * so every field added here is nullable: the tracking module reads pickup / dropoff
 * coordinates when building routes, and the payment module reads them to price a trip.
 */
@Entity
@Table(name = "students")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 160)
    private String fullName;

    @Column(nullable = false, length = 160)
    private String school;

    @Column(nullable = false, length = 16)
    private String grade;

    @Column(name = "pickup_latitude", nullable = false)
    private Double pickupLatitude;

    @Column(name = "pickup_longitude", nullable = false)
    private Double pickupLongitude;

    @Column(name = "pickup_address", nullable = false, length = 255)
    private String pickupAddress;

    @Column(name = "dropoff_latitude", nullable = false)
    private Double dropoffLatitude;

    @Column(name = "dropoff_longitude", nullable = false)
    private Double dropoffLongitude;

    @Column(name = "dropoff_address", nullable = false, length = 255)
    private String dropoffAddress;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parent_id", nullable = false)
    private User parent;

    /**
     * Anything a driver should know before carrying this child: allergies, medication,
     * a condition. Optional - most children have none, so the column is nullable.
     */
    @Column(name = "health_note", length = 500)
    private String healthNote;

    /**
     * FALSE once the parent removes the child. NULL or TRUE means the child is still
     * on the service.
     *
     * <p>Nullable on purpose. Rows written before this column existed have NULL, and
     * {@code ddl-auto=update} cannot add a NOT NULL column to a table that already has
     * rows. Read it through {@link #isOnService()}, never directly, so the NULL case is
     * handled in one place.
     */
    @Column(name = "active")
    private Boolean active;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * True unless the parent removed this child. NULL counts as on the service.
     *
     * <p>Deliberately not called {@code isActive()}: Lombok already generates
     * {@code getActive()} for the field, and two readers of the same property name
     * confuse an object mapper.
     */
    public boolean isOnService() {
        return !Boolean.FALSE.equals(active);
    }
}
