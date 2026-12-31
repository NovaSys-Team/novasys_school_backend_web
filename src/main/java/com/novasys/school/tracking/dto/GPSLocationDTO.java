package com.novasys.school.tracking.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Inbound GPS sample from the driver mobile app.
 * The driver is taken from the login token, not from this body.
 * Validated by the controller; server-side validation
 * (trip ownership, staleness) is applied in the service layer.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GPSLocationDTO {

    @NotNull
    private Long tripId;

    @NotNull
    @DecimalMin(value = "-90.0",  message = "latitude must be between -90 and 90")
    @DecimalMax(value = "90.0",   message = "latitude must be between -90 and 90")
    private Double latitude;

    @NotNull
    @DecimalMin(value = "-180.0", message = "longitude must be between -180 and 180")
    @DecimalMax(value = "180.0",  message = "longitude must be between -180 and 180")
    private Double longitude;

    /** Horizontal accuracy in metres. */
    @Positive
    private Double accuracy;

    /** Ground speed in metres per second. */
    @DecimalMin(value = "0.0")
    private Double speed;

    /** Direction of travel, 0–360 degrees from true north. */
    @DecimalMin(value = "0.0")
    @DecimalMax(value = "360.0")
    private Double heading;

    @NotNull
    private LocalDateTime timestamp;
}
