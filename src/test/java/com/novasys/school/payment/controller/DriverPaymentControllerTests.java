package com.novasys.school.payment.controller;

import com.novasys.school.auth.service.JwtService;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The driver payment API over real HTTP.
 *
 * <p>Set up the same way as {@code ParentApiSecurityTests} and
 * {@code ParentPaymentControllerTests}: a full Spring context with a made-up
 * signing secret, MockMvc built over the web application context with Spring
 * Security applied, and real rows saved through the repositories.
 */
@SpringBootTest(properties = "novasys.jwt.secret=" + DriverPaymentControllerTests.TEST_SECRET)
@Transactional
class DriverPaymentControllerTests {

    static final String TEST_SECRET = "made-up-test-secret-0123456789-abcdefghij";

    private static final String PASSWORD = "made-up-pass-1";

    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository userRepository;
    @Autowired private DriverRepository driverRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;
    private User driverUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        driverUser = userRepository.saveAndFlush(User.builder()
                .email("test.driver@example.com")
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Ruwan Jayasinghe")
                .phone("+94770000002")
                .role(Role.DRIVER)
                .build());

        driverRepository.saveAndFlush(Driver.builder()
                .user(driverUser)
                .licenseNumber("TEST-LICENCE-1")
                .verificationStatus(VerificationStatus.VERIFIED)
                .build());
    }

    /** The question this class exists to answer: how does YearMonth reach the app? */
    @Test
    void theMonthIsSerialisedAsThePlainStringTwentyTwentySixDashTen() throws Exception {
        mockMvc.perform(get("/api/driver/payments/summary")
                        .param("month", "2026-10")
                        .header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.month", is("2026-10")));
    }

    @Test
    void aDriverWithNoInvoicesEarnsNothingButStillGetsASummary() throws Exception {
        mockMvc.perform(get("/api/driver/payments/summary")
                        .param("month", "2026-10")
                        .header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.grossEarnings", is(0.0)))
                .andExpect(jsonPath("$.data.feePercent", is(5.00)))
                .andExpect(jsonPath("$.data.paidCount", is(0)))
                .andExpect(jsonPath("$.data.unpaidCount", is(0)));
    }

    @Test
    void aMonthThatIsNotAMonthIsRejected() throws Exception {
        mockMvc.perform(get("/api/driver/payments/summary")
                        .param("month", "October")
                        .header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Month must look like 2026-10.")));
    }

    @Test
    void aParentTokenCannotReadDriverEarnings() throws Exception {
        User parent = userRepository.saveAndFlush(User.builder()
                .email("test.parent@example.com")
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test Parent")
                .phone("+94770000001")
                .role(Role.PARENT)
                .build());

        mockMvc.perform(get("/api/driver/payments/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.createToken(parent).token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is("This endpoint is only for driver accounts.")));
    }

    private String bearer() {
        return "Bearer " + jwtService.createToken(driverUser).token();
    }
}
