package com.novasys.school.tracking.routing;

import com.novasys.school.tracking.exception.TrackingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The only class that talks to OpenRouteService (openrouteservice.org, OpenStreetMap roads), so
 * another map provider needs changes only here.
 *
 * <p>The key comes from the environment variable NOVASYS_ORS_API_KEY and is never written in code
 * or logs. Without it the application still starts; asking for a route then answers 503.
 */
@Component
@Slf4j
public class OpenRouteServiceClient {

    static final String URL =
            "https://api.heigit.org/openrouteservice/v2/directions/driving-car/geojson";

    private static final String UNAVAILABLE = "The road route is not available right now.";

    private final RestClient restClient;
    private final String apiKey;

    @Autowired
    public OpenRouteServiceClient(@Value("${NOVASYS_ORS_API_KEY:}") String apiKey) {
        this(RestClient.builder().requestFactory(withTimeouts()), apiKey);
    }

    OpenRouteServiceClient(RestClient.Builder builder, String apiKey) {
        this.restClient = builder.build();
        this.apiKey = apiKey.trim();
        if (this.apiKey.isEmpty()) {
            log.warn("NOVASYS_ORS_API_KEY is not set: road routes are switched off.");
        }
    }

    /** The driving route between two places, or a {@link TrackingException} saying why there is none. */
    public RoadRoute findRoute(RoadRoute.Point from, RoadRoute.Point to) {
        if (apiKey.isEmpty()) {
            throw unavailable();
        }

        JsonNode reply;
        try {
            reply = restClient.post()
                    .uri(URL)
                    .header(HttpHeaders.AUTHORIZATION, apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    // GeoJSON order is longitude first.
                    .body(Map.of("coordinates", List.of(
                            List.of(from.longitude(), from.latitude()),
                            List.of(to.longitude(), to.latitude()))))
                    .retrieve()
                    .body(JsonNode.class);
        } catch (HttpClientErrorException.NotFound ex) {
            // Its answer when a place is too far from any road, for example in the sea or a lagoon.
            throw new TrackingException("No road was found between these two places.", HttpStatus.NOT_FOUND);
        } catch (HttpClientErrorException ex) {
            log.warn("OpenRouteService refused the request: HTTP {}", ex.getStatusCode().value());
            throw unavailable();
        } catch (RestClientException ex) {
            log.warn("OpenRouteService could not be reached: {}", ex.getClass().getSimpleName());
            throw unavailable();
        }
        return toRoute(reply);
    }

    private static RoadRoute toRoute(JsonNode reply) {
        JsonNode feature = reply == null ? null : reply.path("features").path(0);
        JsonNode summary = feature == null ? null : feature.path("properties").path("summary");
        JsonNode line = feature == null ? null : feature.path("geometry").path("coordinates");
        if (line == null || !line.isArray() || line.size() < 2) {
            log.warn("OpenRouteService sent a reply without a route");
            throw unavailable();
        }

        List<RoadRoute.Point> points = new ArrayList<>(line.size());
        for (JsonNode point : line) {
            points.add(new RoadRoute.Point(point.path(1).asDouble(), point.path(0).asDouble()));
        }
        // The service leaves a value out when it is zero: two places at the same spot.
        double kilometres = Math.round(summary.path("distance").asDouble(0) / 100.0) / 10.0;
        int minutes = Math.max(1, (int) Math.round(summary.path("duration").asDouble(0) / 60.0));
        return new RoadRoute(kilometres, minutes, List.copyOf(points));
    }

    private static TrackingException unavailable() {
        return new TrackingException(UNAVAILABLE, HttpStatus.SERVICE_UNAVAILABLE);
    }

    private static SimpleClientHttpRequestFactory withTimeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return factory;
    }
}
