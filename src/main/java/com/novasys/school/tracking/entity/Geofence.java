package com.novasys.school.tracking.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Virtual boundary around a {@link RouteStop}.
 *
 * <p>Different arrival and departure radii avoid flapping events
 * when GPS fluctuates near the boundary.
 */
@Entity
@Table(name = "geofences")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Geofence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_stop_id", nullable = false, unique = true)
    private RouteStop routeStop;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @Column(name = "arrival_radius_meters", nullable = false)
    @Builder.Default
    private Integer arrivalRadiusMeters = 100;

    @Column(name = "departure_radius_meters", nullable = false)
    @Builder.Default
    private Integer departureRadiusMeters = 150;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
