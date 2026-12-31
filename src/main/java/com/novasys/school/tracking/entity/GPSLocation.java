package com.novasys.school.tracking.entity;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Trip;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Raw GPS sample reported by a driver's device during an active trip.
 *
 * <p>Index on {@code (trip_id, timestamp)} speeds up the common query
 * "latest location for trip X" and "trip X between times a and b".
 */
@Entity
@Table(
    name = "gps_locations",
    indexes = {
        @Index(name = "idx_gps_locations_trip_timestamp", columnList = "trip_id, timestamp"),
        @Index(name = "idx_gps_locations_trip_id", columnList = "trip_id"),
        @Index(name = "idx_gps_locations_timestamp", columnList = "timestamp")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GPSLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private Driver driver;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    /** Reported horizontal accuracy in metres. */
    @Column
    private Double accuracy;

    /** Ground speed in metres per second. */
    @Column
    private Double speed;

    /** Direction of travel, 0-360 degrees from true north. */
    @Column
    private Double heading;

    /** Device-side timestamp when the fix was taken. */
    @Column(nullable = false)
    private LocalDateTime timestamp;

    /**
     * Server-side validation outcome (accuracy, staleness, trip
     * ownership). Invalid samples are kept for auditing but must
     * never drive the live map or geofencing.
     */
    @Column(name = "is_valid", nullable = false)
    @Builder.Default
    private boolean isValid = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
