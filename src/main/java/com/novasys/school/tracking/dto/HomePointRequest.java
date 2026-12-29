package com.novasys.school.tracking.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * What a driver sends when setting or moving their home point.
 *
 * <p>The coordinate bounds are Sri Lanka's, so a tap on the wrong
 * part of the map is rejected here rather than stored and routed from.
 */
public record HomePointRequest(

        @NotNull(message = "Latitude is required")
        @DecimalMin(value = "5.9", message = "Latitude must be inside Sri Lanka")
        @DecimalMax(value = "9.9", message = "Latitude must be inside Sri Lanka")
        Double latitude,

        @NotNull(message = "Longitude is required")
        @DecimalMin(value = "79.5", message = "Longitude must be inside Sri Lanka")
        @DecimalMax(value = "81.9", message = "Longitude must be inside Sri Lanka")
        Double longitude,

        @Size(max = 300, message = "Address must be at most 300 characters")
        String address
) {
}
