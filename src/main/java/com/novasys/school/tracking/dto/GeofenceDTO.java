package com.novasys.school.tracking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeofenceDTO {

    private Long id;
    private Long routeStopId;
    private Double latitude;
    private Double longitude;
    private Integer arrivalRadiusMeters;
    private Integer departureRadiusMeters;
    private boolean isActive;
    private LocalDateTime createdAt;
}
