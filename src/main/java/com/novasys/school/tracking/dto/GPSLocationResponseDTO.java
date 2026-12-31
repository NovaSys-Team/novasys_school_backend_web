package com.novasys.school.tracking.dto;

import com.novasys.school.tracking.entity.GPSLocation;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Outbound view of a stored GPS sample. Returned instead of the
 * {@link GPSLocation} entity, whose lazy trip/driver links cannot be
 * serialised after the transaction closes.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GPSLocationResponseDTO {

    private Long id;
    private Long tripId;
    private Long driverId;
    private Double latitude;
    private Double longitude;
    private Double accuracy;
    private Double speed;
    private Double heading;
    private LocalDateTime timestamp;
    private boolean valid;

    public static GPSLocationResponseDTO from(GPSLocation g) {
        return GPSLocationResponseDTO.builder()
                .id(g.getId())
                .tripId(g.getTrip().getId())
                .driverId(g.getDriver().getId())
                .latitude(g.getLatitude())
                .longitude(g.getLongitude())
                .accuracy(g.getAccuracy())
                .speed(g.getSpeed())
                .heading(g.getHeading())
                .timestamp(g.getTimestamp())
                .valid(g.isValid())
                .build();
    }
}
