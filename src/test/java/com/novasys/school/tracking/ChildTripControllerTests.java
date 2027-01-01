package com.novasys.school.tracking;

import com.novasys.school.entity.TripStudent;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.AttendanceStatus;
import com.novasys.school.entity.enums.TripStatus;
import com.novasys.school.entity.enums.TripType;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.TripRepository;
import com.novasys.school.repository.UserRepository;
import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.StopType;
import com.novasys.school.tracking.repository.RouteStopRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/tracking/my-trips: how the parent's app learns which trip to show on the live map. */
@SpringBootTest(properties = "novasys.jwt.secret=" + TrackingSecurityTests.TEST_SECRET)
@Transactional
class ChildTripControllerTests {

    @Autowired private WebApplicationContext context;
    @Autowired private EntityManager entityManager;
    @Autowired private UserRepository userRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private RouteStopRepository routeStopRepository;

    private MockMvc mockMvc;
    private TrackingTestData data;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        data = new TrackingTestData(context);
    }

    @Test
    void aParentGetsTheirOwnChildsRunningTrip() throws Exception {
        data.driverUser.setPhone("0771234567");
        userRepository.saveAndFlush(data.driverUser);
        entityManager.persist(TripStudent.builder().trip(data.trip).student(data.amara)
                .attendanceStatus(AttendanceStatus.BOARDED).build());

        myTrips(data.amaraParent)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].tripId", is(data.trip.getId().intValue())))
                .andExpect(jsonPath("$.data[0].tripType", is("MORNING")))
                .andExpect(jsonPath("$.data[0].attendanceStatus", is("BOARDED")))
                .andExpect(jsonPath("$.data[0].childName", is("Amara")))
                .andExpect(jsonPath("$.data[0].homeLatitude", is(6.9)))
                .andExpect(jsonPath("$.data[0].homeLongitude", is(79.855)))
                .andExpect(jsonPath("$.data[0].school", is("Royal College")))
                .andExpect(jsonPath("$.data[0].schoolLatitude", is(6.9271)))
                .andExpect(jsonPath("$.data[0].driverName", is("tracking.driver")))
                .andExpect(jsonPath("$.data[0].driverPhone", is("0771234567")))
                .andExpect(jsonPath("$.data[0].vehiclePlate", is("TRACK-0001")));
    }

    @Test
    void anotherFamilysChildIsNeverMentioned() throws Exception {
        myTrips(data.amaraParent).andExpect(content().string(not(containsString("Binu"))));
        myTrips(data.outsideParent)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void aTripWithoutAttendanceYetIsStillListed() throws Exception {
        myTrips(data.amaraParent)
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].attendanceStatus", nullValue()));
    }

    @Test
    void onlyRunningTripsAreListed() throws Exception {
        for (TripStatus notRunning : new TripStatus[] {
                TripStatus.SCHEDULED, TripStatus.COMPLETED, TripStatus.CANCELLED}) {
            data.setTripStatus(notRunning);
            myTrips(data.amaraParent).andExpect(jsonPath("$.data", hasSize(0)));
        }
    }

    /** A route can hold both stops of a child; each trip uses the one for its time of day. */
    @Test
    void theAfternoonTripUsesTheDropOffStopAndListsTheChildOnce() throws Exception {
        routeStopRepository.saveAndFlush(RouteStop.builder()
                .route(data.route).student(data.amara).stopType(StopType.DROPOFF).stopOrder(3)
                .latitude(6.8800).longitude(79.8700).address("Grandmother's house").build());

        myTrips(data.amaraParent)
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].homeAddress", is("Amara home")));

        data.trip.setTripType(TripType.AFTERNOON);
        tripRepository.saveAndFlush(data.trip);

        myTrips(data.amaraParent)
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].homeAddress", is("Grandmother's house")));
    }

    @Test
    void aRemovedChildIsNotListed() throws Exception {
        data.amara.setActive(false);
        studentRepository.saveAndFlush(data.amara);

        myTrips(data.amaraParent).andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void onlyParentsCanAsk() throws Exception {
        mockMvc.perform(get("/api/tracking/my-trips")).andExpect(status().isUnauthorized());
        myTrips(data.driverUser).andExpect(status().isForbidden());
    }

    private ResultActions myTrips(User user) throws Exception {
        return mockMvc.perform(get("/api/tracking/my-trips")
                .header(HttpHeaders.AUTHORIZATION, data.bearer(user)));
    }
}
