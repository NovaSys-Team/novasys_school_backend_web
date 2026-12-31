package com.novasys.school.tracking.routing;

import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Finds road routes and remembers the recent ones. The free plan allows 2,000 a day and 40 a
 * minute, and the same home and school are asked for again and again.
 */
@Service
public class RoadRouteService {

    static final int REMEMBERED = 500;

    private final OpenRouteServiceClient client;

    private final Map<String, RoadRoute> recent = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, RoadRoute> eldest) {
                    return size() > REMEMBERED;
                }
            });

    public RoadRouteService(OpenRouteServiceClient client) {
        this.client = client;
    }

    public RoadRoute findRoute(RoadRouteRequest request) {
        RoadRoute.Point from = rounded(request.from());
        RoadRoute.Point to = rounded(request.to());
        String key = from + ">" + to;

        RoadRoute known = recent.get(key);
        if (known != null) {
            return known;
        }
        // Not locked while asking: at worst two parents ask for the same new route at once.
        RoadRoute found = client.findRoute(from, to);
        recent.put(key, found);
        return found;
    }

    /** To about 1 metre, so tiny differences in a pin still find the remembered route. */
    private static RoadRoute.Point rounded(RoadRouteRequest.Place place) {
        return new RoadRoute.Point(
                Math.round(place.latitude() * 100_000) / 100_000.0,
                Math.round(place.longitude() * 100_000) / 100_000.0);
    }
}
