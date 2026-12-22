package com.novasys.school.tracking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RouteDTO {

    private Long id;
    private String name;
    private Long driverId;
    private Long vehicleId;
    private String school;
    private Double schoolLatitude;
    private Double schoolLongitude;
    private boolean isActive;
    private Double totalDistanceKm;
    private Integer estimatedDurationMinutes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private List<RouteStopDTO> stops;
}
