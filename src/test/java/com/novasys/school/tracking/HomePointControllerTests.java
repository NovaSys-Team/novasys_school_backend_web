package com.novasys.school.tracking;

import com.novasys.school.auth.service.JwtService;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.UserRepository;
import com.novasys.school.tracking.entity.DriverHomePoint;
import com.novasys.school.tracking.repository.DriverHomePointRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The driver home point API over real HTTP.
 *
 * <p>Set up the same way as {@code DriverPaymentControllerTests}: a full Spring
 * context with a made-up signing secret, MockMvc over the web application context
 * with Spring Security applied, and real rows saved through the repositories.
 */
@SpringBootTest(properties = "novasys.jwt.secret=" + HomePointControllerTests.TEST_SECRET)
@Transactional
class HomePointControllerTests {

    static final String TEST_SECRET = "made-up-test-secret-0123456789-abcdefghij";

    private static final String PASSWORD = "made-up-pass-1";
    private static final String URL = "/api/driver/home-point";

    /** Colombo, well inside the accepted bounds. */
    private static final String COLOMBO_BODY = """
            {"latitude": 6.9271, "longitude": 79.8612, "address": "Test address"}
            """;

    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository userRepository;
    @Autowired private DriverRepository driverRepository;
    @Autowired private DriverHomePointRepository homePointRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;
    private User driverUser;
    private Driver driver;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        homePointRepository.deleteAll();

        driverUser = userRepository.saveAndFlush(User.builder()
                .email("test.driver@example.com")
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Ruwan Jayasinghe")
                .phone("+94770000002")
                .role(Role.DRIVER)
                .build());

        driver = driverRepository.saveAndFlush(Driver.builder()
                .user(driverUser)
                .licenseNumber("TEST-LICENCE-1")
                .verificationStatus(VerificationStatus.VERIFIED)
                .build());
    }

    @Test
    void aVerifiedDriverSavesAHomePointAndReadsTheSameValuesBack() throws Exception {
        mockMvc.perform(put(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(COLOMBO_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is("Home point saved.")))
                .andExpect(jsonPath("$.data.latitude", is(6.9271)))
                .andExpect(jsonPath("$.data.longitude", is(79.8612)))
                .andExpect(jsonPath("$.data.address", is("Test address")));

        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latitude", is(6.9271)))
                .andExpect(jsonPath("$.data.longitude", is(79.8612)))
                .andExpect(jsonPath("$.data.address", is("Test address")));
    }

    /** The driver id is unique, so moving the home point must rewrite the row, not add one. */
    @Test
    void savingTwiceUpdatesTheSameRowInsteadOfAddingASecond() throws Exception {
        mockMvc.perform(put(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(COLOMBO_BODY))
                .andExpect(status().isOk());

        mockMvc.perform(put(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 7.2906, "longitude": 80.6337, "address": "Kandy"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latitude", is(7.2906)))
                .andExpect(jsonPath("$.data.address", is("Kandy")));

        assertThat(homePointRepository.count()).isEqualTo(1);
        assertThat(homePointRepository.findByDriverId(driver.getId()))
                .get()
                .extracting(DriverHomePoint::getLatitude, DriverHomePoint::getAddress)
                .containsExactly(7.2906, "Kandy");
    }

    @Test
    void readingBeforeAnySaveIsNotFound() throws Exception {
        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Home point not set yet.")));
    }

    @Test
    void anUnverifiedDriverCannotSaveAHomePoint() throws Exception {
        driver.setVerificationStatus(VerificationStatus.PENDING);
        driverRepository.saveAndFlush(driver);

        mockMvc.perform(put(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(COLOMBO_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is("Complete verification first.")));

        assertThat(homePointRepository.count()).isZero();
    }

    /** London: a real place, but not one this service will route a school van from. */
    @Test
    void aPointOutsideSriLankaIsRejected() throws Exception {
        mockMvc.perform(put(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 51.5, "longitude": -0.12, "address": "London"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("inside Sri Lanka")));

        assertThat(homePointRepository.count()).isZero();
    }

    @Test
    void aMissingLatitudeIsRejected() throws Exception {
        mockMvc.perform(put(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"longitude": 79.8612, "address": "No latitude"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("Latitude is required")));

        assertThat(homePointRepository.count()).isZero();
    }

    /** An address of only spaces is nothing, so it is stored as nothing rather than as blanks. */
    @Test
    void aBlankAddressIsStoredAsNull() throws Exception {
        mockMvc.perform(put(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude": 6.9271, "longitude": 79.8612, "address": "   "}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.address", is(nullValue())));

        assertThat(homePointRepository.findByDriverId(driver.getId()))
                .get()
                .extracting(DriverHomePoint::getAddress)
                .isNull();
    }

    @Test
    void aRequestWithNoTokenIsUnauthorised() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(COLOMBO_BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aParentTokenCannotReachTheDriverHomePoint() throws Exception {
        User parent = userRepository.saveAndFlush(User.builder()
                .email("test.parent@example.com")
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test Parent")
                .phone("+94770000001")
                .role(Role.PARENT)
                .build());

        mockMvc.perform(get(URL)
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + jwtService.createToken(parent).token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is("This endpoint is only for driver accounts.")));
    }

    private String bearer() {
        return "Bearer " + jwtService.createToken(driverUser).token();
    }
}
