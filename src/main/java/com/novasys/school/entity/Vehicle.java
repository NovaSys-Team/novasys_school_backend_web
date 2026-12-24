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
 * Vehicle (bus / van) assigned to a driver.
 *
 * <p><b>Stub entity.</b> Owned by the admin / fleet module.
 */
@Entity
@Table(name = "vehicles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false, unique = true)
    private Driver driver;

    @Column(name = "plate_number", nullable = false, unique = true, length = 32)
    private String plateNumber;

    @Column(name = "vehicle_type", nullable = false, length = 32)
    private String vehicleType;

    @Column(name = "seat_capacity", nullable = false)
    private Integer seatCapacity;

    @Column(name = "available_seats", nullable = false)
    private Integer availableSeats;

    // --- Vehicle setup data (from D11) ---

    @Column(length = 50)
    private String make;

    @Column(name = "vehicle_model", length = 50)
    private String model;

    @Column(length = 10)
    private String year;

    @Column(length = 30)
    private String color;

    @Column(name = "ac_available", nullable = false)
    @Builder.Default
    private boolean acAvailable = false;

    @Column(name = "female_attendant", nullable = false)
    @Builder.Default
    private boolean femaleAttendant = false;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
