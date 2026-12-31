package com.novasys.school.tracking.routing;

import com.novasys.school.tracking.exception.TrackingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** How replies from OpenRouteService are read. The service itself is never called. */
class OpenRouteServiceClientTests {

    private static final RoadRoute.Point HOME = new RoadRoute.Point(6.90343, 79.89944);
    private static final RoadRoute.Point SCHOOL = new RoadRoute.Point(6.89535, 79.85631);

    private static final String ROUTE = """
            {"features": [{
              "properties": {"summary": {"distance": 7032.4, "duration": 702.1}},
              "geometry": {"coordinates": [[79.8994, 6.9034], [79.88, 6.90], [79.8563, 6.8953]]}
            }]}
            """;

    private MockRestServiceServer server;
    private OpenRouteServiceClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new OpenRouteServiceClient(builder, " made-up-key ");
    }

    @Test
    void readsTheDistanceTimeAndLine() {
        server.expect(once(), requestTo(OpenRouteServiceClient.URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "made-up-key"))
                .andExpect(content().json("""
                        {"coordinates": [[79.89944, 6.90343], [79.85631, 6.89535]]}
                        """))
                .andRespond(withSuccess(ROUTE, MediaType.APPLICATION_JSON));

        RoadRoute route = client.findRoute(HOME, SCHOOL);

        assertThat(route.distanceKm()).isEqualTo(7.0);
        assertThat(route.durationMinutes()).isEqualTo(12);
        // The service sends longitude first; the app gets latitude and longitude by name.
        assertThat(route.points()).hasSize(3).first().isEqualTo(new RoadRoute.Point(6.9034, 79.8994));
        server.verify();
    }

    @Test
    void aPlaceWithNoRoadNearbyIsNotFound() {
        server.expect(requestTo(OpenRouteServiceClient.URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        expectFailure(HttpStatus.NOT_FOUND, "No road was found");
    }

    @Test
    void anUsedUpOrWrongKeyIsReportedAsUnavailable() {
        for (HttpStatus status : new HttpStatus[] {HttpStatus.FORBIDDEN, HttpStatus.TOO_MANY_REQUESTS,
                HttpStatus.BAD_GATEWAY}) {
            server.reset();
            server.expect(requestTo(OpenRouteServiceClient.URL)).andRespond(withStatus(status));
            expectFailure(HttpStatus.SERVICE_UNAVAILABLE, "not available right now");
        }
    }

    @Test
    void noConnectionIsReportedAsUnavailable() {
        server.expect(requestTo(OpenRouteServiceClient.URL)).andRespond(withException(new IOException("offline")));
        expectFailure(HttpStatus.SERVICE_UNAVAILABLE, "not available right now");
    }

    @Test
    void aReplyWithoutARouteIsReportedAsUnavailable() {
        server.expect(requestTo(OpenRouteServiceClient.URL))
                .andRespond(withSuccess("{\"features\": []}", MediaType.APPLICATION_JSON));
        expectFailure(HttpStatus.SERVICE_UNAVAILABLE, "not available right now");
    }

    @Test
    void withoutAKeyNothingIsSent() {
        client = new OpenRouteServiceClient(RestClient.builder(), "");
        expectFailure(HttpStatus.SERVICE_UNAVAILABLE, "not available right now");
    }

    private void expectFailure(HttpStatus status, String message) {
        assertThatExceptionOfType(TrackingException.class)
                .isThrownBy(() -> client.findRoute(HOME, SCHOOL))
                .withMessageContaining(message)
                .satisfies(ex -> assertThat(ex.getStatus()).isEqualTo(status));
    }
}
