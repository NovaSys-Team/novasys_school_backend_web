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
public class TrackingStatusDTO {

    private Long tripId;
    private boolean isTracking;
    private LocalDateTime lastUpdateTime;
    private long totalPointsReceived;
    private Double averageSpeed;
    private boolean isLive;
}
