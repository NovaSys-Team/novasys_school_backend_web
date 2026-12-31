package com.novasys.school.tracking.dto;

import com.novasys.school.tracking.entity.enums.EventType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeofenceEventDTO {

    private Long id;
    private Long geofenceId;
    private Long tripId;
    private Long driverId;
    private Long routeStopId;
    private String stopAddress;
    private EventType eventType;
    private Double distanceMeters;
    private Double latitude;
    private Double longitude;
    private LocalDateTime timestamp;
    private LocalDateTime createdAt;
}
