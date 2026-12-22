package com.novasys.school.entity;

import com.novasys.school.entity.enums.TripStatus;
import com.novasys.school.entity.enums.TripType;
import com.novasys.school.tracking.entity.Route;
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
 * One scheduled or active bus run.
 *
 * <p><b>Stub entity.</b> Owned by the driver / trip module. A Trip
 * executes a given Route with a specific Driver and Vehicle on a
 * specific date.
 */
@Entity
@Table(
    name = "trips",
    indexes = {
        @Index(name = "idx_trips_driver_date", columnList = "driver_id, trip_date"),
        @Index(name = "idx_trips_status", columnList = "trip_status")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Trip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private Driver driver;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @Enumerated(EnumType.STRING)
    @Column(name = "trip_type", nullable = false, length = 16)
    private TripType tripType;

    @Enumerated(EnumType.STRING)
    @Column(name = "trip_status", nullable = false, length = 16)
    @Builder.Default
    private TripStatus tripStatus = TripStatus.SCHEDULED;

    @Column(name = "start_time")
    private LocalDateTime startTime;

    @Column(name = "end_time")
    private LocalDateTime endTime;

    @Column(name = "trip_date", nullable = false)
    private LocalDate tripDate;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
