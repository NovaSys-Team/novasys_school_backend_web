package com.novasys.school.tracking.entity;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Trip;
import com.novasys.school.tracking.entity.enums.EventType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Record of a bus crossing a {@link Geofence} boundary during a trip.
 * These are prompts for the driver, not attendance changes.
 */
@Entity
@Table(
    name = "geofence_events",
    indexes = {
        @Index(name = "idx_geofence_events_trip_time", columnList = "trip_id, timestamp"),
        @Index(name = "idx_geofence_events_geofence", columnList = "geofence_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GeofenceEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "geofence_id", nullable = false)
    private Geofence geofence;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private Driver driver;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 16)
    private EventType eventType;

    /** Haversine distance from bus to geofence centre at trigger time. */
    @Column(name = "distance_meters", nullable = false)
    private Double distanceMeters;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @Column(nullable = false)
    private LocalDateTime timestamp;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
