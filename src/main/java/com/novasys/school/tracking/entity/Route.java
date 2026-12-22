package com.novasys.school.tracking.entity;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Vehicle;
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
 * A pickup / drop-off route served by one driver and one vehicle.
 * Owned by the tracking & routing module (Chamika).
 */
@Entity
@Table(name = "routes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Route {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 160)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private Driver driver;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private Vehicle vehicle;

    @Column(nullable = false, length = 160)
    private String school;

    @Column(name = "school_latitude", nullable = false)
    private Double schoolLatitude;

    @Column(name = "school_longitude", nullable = false)
    private Double schoolLongitude;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = true;

    /** Length of the generated route in kilometres. */
    @Column(name = "total_distance_km")
    private Double totalDistanceKm;

    /** Estimated total driving time in minutes. */
    @Column(name = "estimated_duration_minutes")
    private Integer estimatedDurationMinutes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
