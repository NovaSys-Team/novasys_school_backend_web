package com.novasys.school.tracking;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.TripStatus;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.tracking.repository.GPSLocationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Who may use each tracking endpoint, over real HTTP with real login tokens. */
@SpringBootTest(properties = "novasys.jwt.secret=" + TrackingSecurityTests.TEST_SECRET)
@Transactional
class TrackingSecurityTests {

    static final String TEST_SECRET = "made-up-test-secret-0123456789-abcdefghij";

    @Autowired private WebApplicationContext context;
    @Autowired private GPSLocationRepository gpsLocationRepository;
    @Autowired private DriverRepository driverRepository;
    @Autowired private StudentRepository studentRepository;

    private MockMvc mockMvc;
    private TrackingTestData data;
    private String tripUrl;
    private String routeUrl;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        data = new TrackingTestData(context);
        tripUrl = "/api/tracking/trips/" + data.trip.getId();
        routeUrl = "/api/tracking/routes/" + data.route.getId();
    }

    // ---------- login ----------

    @Test
    void everyTrackingEndpointNeedsALogin() throws Exception {
        for (String url : List.of(tripUrl + "/location/latest", tripUrl + "/location/history", tripUrl + "/status",
                tripUrl + "/route", tripUrl + "/geofence/status", routeUrl, routeUrl + "/stops",
                "/api/tracking/geofences/route/" + data.route.getId())) {
            call(HttpMethod.GET, url, null).andExpect(status().isUnauthorized());
        }
        call(HttpMethod.POST, "/api/tracking/location", null).andExpect(status().isUnauthorized());
        call(HttpMethod.DELETE, routeUrl, null).andExpect(status().isUnauthorized());
        call(HttpMethod.POST, tripUrl + "/absence/" + data.amara.getId(), null).andExpect(status().isUnauthorized());
    }

    // ---------- sending GPS ----------

    @Test
    void theTripsDriverCanSendALocation() throws Exception {
        sendGps(data.driverUser)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.valid", is(true)))
                .andExpect(jsonPath("$.data.driverId", is(data.driver.getId().intValue())));
    }

    /** The old API trusted a driverId in the body; now it is ignored and the token decides. */
    @Test
    void anotherDriverCannotSendALocationEvenByClaimingTheRightDriverId() throws Exception {
        String body = data.gpsBody(6.90, 79.85)
                .replaceFirst("\\{", "{\"driverId\": " + data.driver.getId() + ", ");
        mockMvc.perform(request(HttpMethod.POST, "/api/tracking/location")
                        .header(HttpHeaders.AUTHORIZATION, data.bearer(data.otherDriverUser))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());

        assertThat(gpsLocationRepository.countByTripIdAndIsValidTrue(data.trip.getId())).isZero();
    }

    @Test
    void aParentCannotSendALocation() throws Exception {
        sendGps(data.amaraParent).andExpect(status().isForbidden());
    }

    @Test
    void aSuspendedDriverLosesAccess() throws Exception {
        data.driver.setVerificationStatus(VerificationStatus.SUSPENDED);
        driverRepository.saveAndFlush(data.driver);

        sendGps(data.driverUser).andExpect(status().isForbidden());
        call(HttpMethod.GET, tripUrl + "/route", data.driverUser).andExpect(status().isForbidden());
        call(HttpMethod.GET, routeUrl, data.driverUser).andExpect(status().isForbidden());
    }

    // ---------- following the bus ----------

    @Test
    void aParentWithAChildOnTheTripSeesTheBus() throws Exception {
        sendGps(data.driverUser).andExpect(status().isCreated());

        call(HttpMethod.GET, tripUrl + "/location/latest", data.amaraParent)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latitude", is(6.9)));
        call(HttpMethod.GET, tripUrl + "/status", data.amaraParent).andExpect(status().isOk());
    }

    @Test
    void peopleOutsideTheTripSeeNothing() throws Exception {
        sendGps(data.driverUser).andExpect(status().isCreated());

        for (User outsider : List.of(data.outsideParent, data.otherDriverUser)) {
            for (String path : List.of("/location/latest", "/status", "/route", "/geofence/status")) {
                call(HttpMethod.GET, tripUrl + path, outsider).andExpect(status().isNotFound());
            }
        }
        call(HttpMethod.GET, tripUrl + "/location/history", data.otherDriverUser).andExpect(status().isNotFound());
    }

    @Test
    void aParentWhoRemovedTheirChildCanNoLongerFollowTheBus() throws Exception {
        data.amara.setActive(false);
        studentRepository.saveAndFlush(data.amara);

        call(HttpMethod.GET, tripUrl + "/status", data.amaraParent).andExpect(status().isNotFound());
    }

    /** After the trip the last position is where the van is parked: the driver's home. */
    @Test
    void parentsCannotSeeWhereTheBusIsOnceTheTripHasEnded() throws Exception {
        sendGps(data.driverUser).andExpect(status().isCreated());
        data.setTripStatus(TripStatus.COMPLETED);

        call(HttpMethod.GET, tripUrl + "/location/latest", data.amaraParent).andExpect(status().isConflict());
        call(HttpMethod.GET, tripUrl + "/location/latest", data.driverUser).andExpect(status().isOk());
    }

    @Test
    void onlyTheDriverAndAdminsGetTheFullTrack() throws Exception {
        call(HttpMethod.GET, tripUrl + "/location/history", data.amaraParent).andExpect(status().isForbidden());
        call(HttpMethod.GET, tripUrl + "/location/history", data.driverUser).andExpect(status().isOk());
        call(HttpMethod.GET, tripUrl + "/location/history", data.admin).andExpect(status().isOk());
    }

    /** Otherwise a stranger could count through the ids to learn which trips are real. */
    @Test
    void someoneElsesTripLooksExactlyLikeOneThatDoesNotExist() throws Exception {
        String real = "/api/tracking/trips/" + data.trip.getId() + "/status";

        call(HttpMethod.GET, real, data.outsideParent)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("Trip not found: " + data.trip.getId())));
        call(HttpMethod.GET, "/api/tracking/trips/999999/status", data.outsideParent)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("Trip not found: 999999")));
    }

    // ---------- children's homes ----------

    @Test
    void aParentSeesOnlyTheirOwnChildsStopOnTheRoute() throws Exception {
        call(HttpMethod.GET, tripUrl + "/route", data.amaraParent)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stops[*].studentName", contains("Amara")))
                .andExpect(content().string(not(containsString("Binu"))));

        call(HttpMethod.GET, tripUrl + "/route", data.driverUser)
                .andExpect(jsonPath("$.data.stops[*].studentName", contains("Amara", "Binu")));
    }

    @Test
    void aParentSeesOnlyArrivalsAtTheirOwnChildsStop() throws Exception {
        sendGps(data.driverUser).andExpect(status().isCreated()); // at Amara's stop

        call(HttpMethod.GET, tripUrl + "/geofence/status", data.amaraParent)
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].eventType", is("ARRIVAL")));
        call(HttpMethod.GET, tripUrl + "/geofence/status", data.binuParent)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    // ---------- absences ----------

    @Test
    void aParentReportsAndCancelsAnAbsenceForTheirOwnChild() throws Exception {
        String child = "/" + data.amara.getId();
        call(HttpMethod.POST, tripUrl + "/absence" + child, data.amaraParent)
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Binu"))));
        call(HttpMethod.GET, tripUrl + "/route", data.driverUser)
                .andExpect(jsonPath("$.data.stops[*].studentName", contains("Binu")));

        call(HttpMethod.POST, tripUrl + "/return" + child, data.amaraParent).andExpect(status().isOk());
        call(HttpMethod.GET, tripUrl + "/route", data.driverUser)
                .andExpect(jsonPath("$.data.stops[*].studentName", contains("Amara", "Binu")));
    }

    @Test
    void nobodyElseCanReportThatChildAbsent() throws Exception {
        String url = tripUrl + "/absence/" + data.amara.getId();
        for (User other : List.of(data.binuParent, data.outsideParent)) {
            call(HttpMethod.POST, url, other).andExpect(status().isNotFound());
        }
        call(HttpMethod.POST, url, data.driverUser).andExpect(status().isForbidden()); // wrong account type
        call(HttpMethod.POST, tripUrl + "/absence/999999", data.amaraParent).andExpect(status().isNotFound());
    }

    // ---------- routes and geofences ----------

    @Test
    void aDriverUsesOnlyTheirOwnRoute() throws Exception {
        String byDriver = "/api/tracking/routes/driver/" + data.driver.getId();
        String geofences = "/api/tracking/geofences/route/" + data.route.getId();
        String events = "/api/tracking/geofences/events/trip/" + data.trip.getId();

        for (String url : List.of(routeUrl, routeUrl + "/stops", byDriver, geofences, events)) {
            call(HttpMethod.GET, url, data.driverUser).andExpect(status().isOk());
            call(HttpMethod.GET, url, data.otherDriverUser).andExpect(status().isNotFound());
            call(HttpMethod.GET, url, data.amaraParent).andExpect(status().isForbidden());
        }
        call(HttpMethod.PUT, routeUrl + "/build", data.driverUser).andExpect(status().isOk());
        call(HttpMethod.PUT, routeUrl + "/build", data.otherDriverUser).andExpect(status().isNotFound());
        reorder(data.driverUser).andExpect(status().isOk());
        reorder(data.otherDriverUser).andExpect(status().isNotFound());
    }

    @Test
    void onlyAnAdminChangesRoutesAndGeofences() throws Exception {
        String stopUrl = "/api/tracking/routes/stops/" + data.binuStop.getId();
        for (User user : List.of(data.driverUser, data.amaraParent)) {
            call(HttpMethod.DELETE, routeUrl, user).andExpect(status().isForbidden());
            call(HttpMethod.DELETE, stopUrl, user).andExpect(status().isForbidden());
            call(HttpMethod.POST, "/api/tracking/geofences/route/" + data.route.getId(), user)
                    .andExpect(status().isForbidden());
            call(HttpMethod.POST, routeUrl + "/stops", user).andExpect(status().isForbidden());
        }
        call(HttpMethod.DELETE, stopUrl, data.admin).andExpect(status().isOk());
        call(HttpMethod.DELETE, routeUrl, data.admin).andExpect(status().isOk());
    }

    // ---------- helpers ----------

    /** One sample at Amara's stop. */
    private ResultActions sendGps(User user) throws Exception {
        return mockMvc.perform(request(HttpMethod.POST, "/api/tracking/location")
                .header(HttpHeaders.AUTHORIZATION, data.bearer(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(data.gpsBody(6.9000, 79.8550)));
    }

    private ResultActions reorder(User user) throws Exception {
        return mockMvc.perform(request(HttpMethod.PUT, routeUrl + "/stops/reorder")
                .header(HttpHeaders.AUTHORIZATION, data.bearer(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content("[" + data.binuStop.getId() + "," + data.amaraStop.getId() + "]"));
    }

    private ResultActions call(HttpMethod method, String url, User user) throws Exception {
        var request = request(method, url);
        if (user != null) {
            request.header(HttpHeaders.AUTHORIZATION, data.bearer(user));
        }
        return mockMvc.perform(request);
    }
}
