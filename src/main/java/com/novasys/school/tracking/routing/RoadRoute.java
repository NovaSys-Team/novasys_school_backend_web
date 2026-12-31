package com.novasys.school.tracking.routing;

import java.util.List;

/**
 * The way by road between two places.
 *
 * @param distanceKm      road distance, to 0.1 km
 * @param durationMinutes driving time without traffic, at least 1
 * @param points          the road's line, in order, ready to draw on a map
 */
public record RoadRoute(double distanceKm, int durationMinutes, List<Point> points) {

    public record Point(double latitude, double longitude) {
    }
}
