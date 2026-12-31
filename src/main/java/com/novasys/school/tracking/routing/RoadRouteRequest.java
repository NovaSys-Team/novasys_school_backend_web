package com.novasys.school.tracking.routing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/** Two places in Sri Lanka to find the way between. Sent as a body, so homes never appear in a URL. */
public record RoadRouteRequest(
        @NotNull(message = "From is required") @Valid Place from,
        @NotNull(message = "To is required") @Valid Place to) {

    public record Place(
            @NotNull(message = "Latitude is required")
            @DecimalMin(value = "5.9", message = "Latitude must be inside Sri Lanka")
            @DecimalMax(value = "9.9", message = "Latitude must be inside Sri Lanka")
            Double latitude,

            @NotNull(message = "Longitude is required")
            @DecimalMin(value = "79.5", message = "Longitude must be inside Sri Lanka")
            @DecimalMax(value = "81.9", message = "Longitude must be inside Sri Lanka")
            Double longitude) {
    }
}
