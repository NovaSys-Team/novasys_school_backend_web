package com.novasys.school.tracking.dto;

import com.novasys.school.tracking.entity.DriverHomePoint;

import java.time.LocalDateTime;

/**
 * A driver's home point as it is returned to that driver.
 *
 * <p>Carries no driver id and no entity, so the home point of one
 * driver can never leak through another module's response.
 */
public record HomePointResponse(
        Double latitude,
        Double longitude,
        String address,
        LocalDateTime updatedAt
) {

    public static HomePointResponse from(DriverHomePoint p) {
        return new HomePointResponse(
                p.getLatitude(),
                p.getLongitude(),
                p.getAddress(),
                p.getUpdatedAt()
        );
    }
}
