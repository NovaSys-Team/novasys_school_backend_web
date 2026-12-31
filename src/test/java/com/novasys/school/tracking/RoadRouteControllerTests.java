package com.novasys.school.tracking;

import com.novasys.school.entity.User;
import com.novasys.school.tracking.exception.TrackingException;
import com.novasys.school.tracking.routing.OpenRouteServiceClient;
import com.novasys.school.tracking.routing.RoadRoute;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /api/tracking/road-route over real HTTP, with the map service replaced by a stand-in. */
@SpringBootTest(properties = "novasys.jwt.secret=" + TrackingSecurityTests.TEST_SECRET)
@Transactional
class RoadRouteControllerTests {

    private static final RoadRoute ROUTE = new RoadRoute(7.0, 12, List.of(
            new RoadRoute.Point(6.9034, 79.8994), new RoadRoute.Point(6.8953, 79.8563)));

    @Autowired private WebApplicationContext context;
    @MockitoBean private OpenRouteServiceClient client;

    private MockMvc mockMvc;
    private TrackingTestData data;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        data = new TrackingTestData(context);
    }

    @Test
    void aParentGetsTheRouteFromHomeToSchool() throws Exception {
        when(client.findRoute(any(), any())).thenReturn(ROUTE);

        ask(data.amaraParent, body(6.9034, 79.8994))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.distanceKm", is(7.0)))
                .andExpect(jsonPath("$.data.durationMinutes", is(12)))
                .andExpect(jsonPath("$.data.points", hasSize(2)))
                .andExpect(jsonPath("$.data.points[0].latitude", is(6.9034)));
    }

    /** The free plan is limited, so the same home and school are asked for only once. */
    @Test
    void theSameRouteIsAskedForOnlyOnce() throws Exception {
        when(client.findRoute(any(), any())).thenReturn(ROUTE);

        ask(data.amaraParent, body(6.911111, 79.901111)).andExpect(status().isOk());
        ask(data.binuParent, body(6.911112, 79.901112)).andExpect(status().isOk()); // 10 cm away
        ask(data.driverUser, body(6.92, 79.91)).andExpect(status().isOk());

        verify(client, times(2)).findRoute(any(), any());
    }

    @Test
    void aFailureIsPassedOnAndNotRemembered() throws Exception {
        when(client.findRoute(any(), any()))
                .thenThrow(new TrackingException("The road route is not available right now.",
                        HttpStatus.SERVICE_UNAVAILABLE))
                .thenReturn(ROUTE);

        ask(data.amaraParent, body(6.93, 79.92))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message", containsString("not available right now")));
        ask(data.amaraParent, body(6.93, 79.92)).andExpect(status().isOk());
    }

    @Test
    void placesOutsideSriLankaOrMissingAreRefused() throws Exception {
        ask(data.amaraParent, body(51.5, -0.12)).andExpect(status().isBadRequest());
        ask(data.amaraParent, "{\"from\": {\"latitude\": 6.9, \"longitude\": 79.9}}")
                .andExpect(status().isBadRequest());
        verifyNoInteractions(client);
    }

    @Test
    void aLoginIsNeeded() throws Exception {
        ask(null, body(6.9, 79.9)).andExpect(status().isUnauthorized());
        verifyNoInteractions(client);
    }

    private static String body(double latitude, double longitude) {
        return """
                {"from": {"latitude": %s, "longitude": %s}, "to": {"latitude": 6.89535, "longitude": 79.85631}}
                """.formatted(latitude, longitude);
    }

    private ResultActions ask(User user, String body) throws Exception {
        var request = request(HttpMethod.POST, "/api/tracking/road-route")
                .contentType(MediaType.APPLICATION_JSON).content(body);
        if (user != null) {
            request.header(HttpHeaders.AUTHORIZATION, data.bearer(user));
        }
        return mockMvc.perform(request);
    }
}
