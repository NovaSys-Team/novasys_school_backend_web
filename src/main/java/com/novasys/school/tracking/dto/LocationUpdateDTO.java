package com.novasys.school.tracking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Outbound payload broadcast on /topic/trips/{tripId}/location.
 * Carries only what subscribers need to render the live map —
 * never raw accuracy/validation flags.
 *
 * <p>{@code isLive = false} tells the client to label the
 * dot as "last known" instead of pretending GPS is current.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LocationUpdateDTO {

    private Long tripId;
    private Double latitude;
    private Double longitude;
    private Double speed;
    private Double heading;
    private LocalDateTime timestamp;
    private boolean isLive;
}
