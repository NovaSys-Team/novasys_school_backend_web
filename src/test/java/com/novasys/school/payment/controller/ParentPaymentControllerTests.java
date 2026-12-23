package com.novasys.school.payment.controller;

import com.novasys.school.auth.service.JwtService;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.Vehicle;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.payment.entity.DriverPricing;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.repository.DriverPricingRepository;
import com.novasys.school.payment.service.InvoiceService;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.UserRepository;
import com.novasys.school.repository.VehicleRepository;
import com.novasys.school.tracking.entity.Route;
import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.StopType;
import com.novasys.school.tracking.repository.RouteRepository;
import com.novasys.school.tracking.repository.RouteStopRepository;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The parent payment API over real HTTP: who may call it, what the validation
 * refuses, and one complete pay-and-receipt journey.
 *
 * <p>Set up the same way as {@code ParentApiSecurityTests}: a full Spring context
 * with a made-up signing secret, MockMvc built over the web application context
 * with Spring Security applied, and real rows saved through the repositories.
 */
@SpringBootTest(properties = "novasys.jwt.secret=" + ParentPaymentControllerTests.TEST_SECRET)
@Transactional
class ParentPaymentControllerTests {

    static final String TEST_SECRET = "made-up-test-secret-0123456789-abcdefghij";

    private static final String PASSWORD = "made-up-pass-1";
    /**
     * The month the seeded invoice belongs to.
     *
     * <p>It has to be the CURRENT month: the summary endpoint now builds this
     * month's invoice when a parent has none, so seeding a past month would
     * leave the parent owing two months and this suite would be testing an
     * accident rather than the flow.
     */
    private static final YearMonth BILLING_MONTH = YearMonth.now();

    /** Invoices fall due on the 22nd of the month being billed. */
    private static final int DUE_DAY = 22;

    /** Pickup and school share a longitude, so the distance is exactly 6.40 km. */
    private static final double PICKUP_LAT = 6.9271;
    private static final double PICKUP_LON = 79.8612;
    private static final double SCHOOL_LAT_6_40_KM = 6.9846565828;

    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository userRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private DriverRepository driverRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStopRepository routeStopRepository;
    @Autowired private DriverPricingRepository driverPricingRepository;
    @Autowired private InvoiceService invoiceService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;
    private User parent;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        parent = saveUser("test.parent@example.com", Role.PARENT);
    }

    // ---------- 1. no token ----------

    @Test
    void theSummaryNeedsATokenAtAll() throws Exception {
        mockMvc.perform(get("/api/parent/payments/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success", is(false)));
    }

    // ---------- 2. driver token ----------

    @Test
    void aDriverTokenCannotReachTheParentPaymentApi() throws Exception {
        User driver = saveUser("test.driver@example.com", Role.DRIVER);

        mockMvc.perform(get("/api/parent/payments/summary")
                        .header(HttpHeaders.AUTHORIZATION, bearer(driver)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success", is(false)));
    }

    // ---------- 3. parent token ----------

    @Test
    void aParentTokenGetsASummaryEvenWithNoInvoicesYet() throws Exception {
        mockMvc.perform(get("/api/parent/payments/summary")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data", notNullValue()))
                .andExpect(jsonPath("$.data.outstanding", is(0.0)))
                .andExpect(jsonPath("$.data.currentInvoice").doesNotExist());
    }

    // ---------- 4. validation ----------

    @Test
    void payingWithoutAPaymentMethodIsRejectedAsABadRequest() throws Exception {
        mockMvc.perform(post("/api/parent/payments/1/pay")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"simulateFailure\":false}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- 5. another parent's invoice ----------

    @Test
    void payingAnotherParentsInvoiceLooksLikeAMissingInvoice() throws Exception {
        User otherParent = saveUser("other.parent@example.com", Role.PARENT);
        PaymentInvoice theirInvoice = seedTransportAndInvoiceFor(otherParent);

        mockMvc.perform(post("/api/parent/payments/" + theirInvoice.getId() + "/pay")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"CARD\",\"simulateFailure\":false}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("Invoice not found.")));
    }

    // ---------- 6. the full happy path ----------

    @Test
    void aParentCanSeeWhatIsOwedPayItAndReadTheReceipt() throws Exception {
        PaymentInvoice invoice = seedTransportAndInvoiceFor(parent);
        String token = bearer(parent);

        // The invoice exists and 6.40 km x 1200 x BOTH_TRIPS = 7,680.
        mockMvc.perform(get("/api/parent/payments/summary").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.outstanding", is(7680.00)))
                .andExpect(jsonPath("$.data.currentInvoice.invoiceNo", is(invoice.getInvoiceNo())))
                .andExpect(jsonPath("$.data.currentInvoice.status", is("PENDING")))
                .andExpect(jsonPath("$.data.currentInvoice.lines[0].amount", is(7680.00)))
                .andExpect(jsonPath("$.data.currentInvoice.lines[0].distanceKm", is(6.40)))
                .andExpect(jsonPath("$.data.nearestDueDate",
                        is(BILLING_MONTH.atDay(DUE_DAY).toString())));

        // Pay it by card.
        String reference = com.jayway.jsonpath.JsonPath.read(
                mockMvc.perform(post("/api/parent/payments/" + invoice.getId() + "/pay")
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"method\":\"CARD\",\"simulateFailure\":false}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.success", is(true)))
                        .andExpect(jsonPath("$.data.status", is("CONFIRMED")))
                        .andExpect(jsonPath("$.data.method", is("CARD")))
                        .andExpect(jsonPath("$.data.amount", is(7680.00)))
                        .andExpect(jsonPath("$.data.simulated", is(true)))
                        .andExpect(jsonPath("$.data.paidAt", notNullValue()))
                        .andReturn().getResponse().getContentAsString(),
                "$.data.reference");

        // Nothing is owed any more.
        mockMvc.perform(get("/api/parent/payments/summary").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outstanding", is(0.0)))
                .andExpect(jsonPath("$.data.currentInvoice").doesNotExist());

        // The payment is in the history, exactly once.
        mockMvc.perform(get("/api/parent/payments/history").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", is(1)))
                .andExpect(jsonPath("$.data[0].reference", is(reference)))
                .andExpect(jsonPath("$.data[0].status", is("CONFIRMED")));

        // And the receipt can be read back.
        mockMvc.perform(get("/api/parent/payments/receipts/" + reference)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.receiptNumber", is("R-" + reference)))
                .andExpect(jsonPath("$.data.amount", is(7680.00)))
                .andExpect(jsonPath("$.data.parentName", is("Test PARENT")))
                .andExpect(jsonPath("$.data.invoice.status", is("PAID")));

        // Paying a second time is refused.
        mockMvc.perform(post("/api/parent/payments/" + invoice.getId() + "/pay")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"CARD\",\"simulateFailure\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", is("This invoice has already been paid.")));
    }

    @Test
    void theInvoicesListShowsTheParentsOwnInvoice() throws Exception {
        PaymentInvoice invoice = seedTransportAndInvoiceFor(parent);

        mockMvc.perform(get("/api/parent/payments/invoices")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", is(1)))
                .andExpect(jsonPath("$.data[0].invoiceNo", is(invoice.getInvoiceNo())))
                .andExpect(jsonPath("$.data[0].lines.length()", is(1)));
    }

    // ---------- the invoice the summary builds ----------

    @Test
    void aParentWithTransportButNoInvoiceGetsOneBuiltOnTheirFirstSummary() throws Exception {
        seedTransportFor(parent);
        String token = bearer(parent);

        // Nothing has been billed yet.
        mockMvc.perform(get("/api/parent/payments/invoices").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", is(0)));

        // Asking for the summary builds it: 6.40 km x 1200 x BOTH_TRIPS = 7,680.
        mockMvc.perform(get("/api/parent/payments/summary").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outstanding", is(7680.00)))
                .andExpect(jsonPath("$.data.currentInvoice.billingMonth",
                        is(BILLING_MONTH.atDay(1).toString())))
                .andExpect(jsonPath("$.data.currentInvoice.lines.length()", is(1)));

        // Asking again must not bill them a second time.
        mockMvc.perform(get("/api/parent/payments/summary").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outstanding", is(7680.00)));

        mockMvc.perform(get("/api/parent/payments/invoices").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", is(1)));
    }

    @Test
    void aParentWithNoTransportSeesAnEmptySummaryRatherThanAnError() throws Exception {
        // No child, no route, no driver price: there is nothing to bill. The
        // refusal from the invoice builder must never reach the parent.
        mockMvc.perform(get("/api/parent/payments/summary")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.outstanding", is(0.0)))
                .andExpect(jsonPath("$.data.currentInvoice").doesNotExist());

        mockMvc.perform(get("/api/parent/payments/invoices")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", is(0)));
    }

    // ---------- the new driver chain ----------

    @Test
    void aParentTokenCannotReachTheDriverPaymentApi() throws Exception {
        mockMvc.perform(get("/api/driver/payments/bank-account")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("This endpoint is only for driver accounts.")));
    }

    @Test
    void theDriverPaymentApiNeedsATokenAtAll() throws Exception {
        mockMvc.perform(get("/api/driver/payments/bank-account"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success", is(false)));
    }

    // ---------- seeding ----------

    /**
     * Builds a whole working example for one parent: a child, a verified driver
     * with a vehicle, an active route with a PICKUP stop, and a price per km.
     * Then creates that parent's invoice for {@link #BILLING_MONTH}.
     */
    private PaymentInvoice seedTransportAndInvoiceFor(User invoiceParent) {
        seedTransportFor(invoiceParent);
        return invoiceService.createMonthlyInvoice(invoiceParent.getId(), BILLING_MONTH);
    }

    /** The same working example, but with NO invoice built for it. */
    private void seedTransportFor(User invoiceParent) {
        String tag = String.valueOf(invoiceParent.getId());

        User driverUser = saveUser("driver" + tag + "@example.com", Role.DRIVER);
        driverUser.setFullName("Ruwan Jayasinghe");
        userRepository.saveAndFlush(driverUser);

        Driver driver = driverRepository.saveAndFlush(Driver.builder()
                .user(driverUser)
                .licenseNumber("LICENCE-" + tag)
                .verificationStatus(VerificationStatus.VERIFIED)
                .build());

        Vehicle vehicle = vehicleRepository.saveAndFlush(Vehicle.builder()
                .driver(driver)
                .plateNumber("NA-" + tag)
                .vehicleType("VAN")
                .seatCapacity(14)
                .availableSeats(10)
                .build());

        Student child = studentRepository.saveAndFlush(Student.builder()
                .fullName("Sanuli")
                .school("Visakha Vidyalaya")
                .grade("6")
                .pickupLatitude(PICKUP_LAT)
                .pickupLongitude(PICKUP_LON)
                .pickupAddress("Test pickup address")
                .dropoffLatitude(SCHOOL_LAT_6_40_KM)
                .dropoffLongitude(PICKUP_LON)
                .dropoffAddress("Visakha Vidyalaya")
                .parent(invoiceParent)
                .build());

        Route route = routeRepository.saveAndFlush(Route.builder()
                .name("Morning route " + tag)
                .driver(driver)
                .vehicle(vehicle)
                .school("Visakha Vidyalaya")
                .schoolLatitude(SCHOOL_LAT_6_40_KM)
                .schoolLongitude(PICKUP_LON)
                .isActive(true)
                .build());

        routeStopRepository.saveAndFlush(RouteStop.builder()
                .route(route)
                .student(child)
                .stopType(StopType.PICKUP)
                .latitude(PICKUP_LAT)
                .longitude(PICKUP_LON)
                .address("Test pickup address")
                .stopOrder(1)
                .isActive(true)
                .build());

        driverPricingRepository.saveAndFlush(DriverPricing.builder()
                .driver(driver)
                .pricePerKm(new BigDecimal("1200.00"))
                .effectiveFrom(LocalDate.of(2026, 1, 1))
                .isActive(true)
                .build());
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.createToken(user).token();
    }

    private User saveUser(String email, Role role) {
        return userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test " + role)
                .phone("+94770000000")
                .role(role)
                .build());
    }
}
