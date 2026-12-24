package com.novasys.school.payment.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.Vehicle;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.payment.dto.PaymentSummaryResponse;
import com.novasys.school.driver.entity.DriverPricing;
import com.novasys.school.payment.entity.enums.PaymentMethod;
import com.novasys.school.payment.repository.PaymentRepository;
import com.novasys.school.driver.repository.DriverPricingRepository;
import com.novasys.school.payment.repository.PaymentInvoiceRepository;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.UserRepository;
import com.novasys.school.repository.VehicleRepository;
import com.novasys.school.tracking.entity.Route;
import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.StopType;
import com.novasys.school.tracking.repository.RouteRepository;
import com.novasys.school.tracking.repository.RouteStopRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * The parent summary against a transaction that really commits.
 *
 * <p><b>Why this class exists, and why it must not be {@code @Transactional}.</b>
 * {@code ParentPaymentControllerTests} already asks for the summary of a parent
 * with no transport and sees a clean, empty answer - but that whole class is
 * {@code @Transactional}, so the summary joins the test's own transaction and
 * that transaction is rolled back at the end of the test instead of being
 * committed. A transaction that is never committed can never fail to commit,
 * which is exactly the failure a real phone hit:
 *
 * <pre>
 * Transaction silently rolled back because it has been marked as rollback-only
 * </pre>
 *
 * <p>So these tests deliberately run with no test transaction at all. Each one
 * calls the service the way the controller does, lets Spring open, commit and
 * close a real transaction, and cleans its own rows up afterwards.
 */
// NON_KEYWORDS=YEAR is repeated here because this class overrides the datasource
// url, so the setting in src/test/resources/application.properties does not apply.
// Remove it if the Vehicle entity's "year" column is ever renamed.
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:paymentCommitTests;DB_CLOSE_DELAY=-1;NON_KEYWORDS=YEAR")
class ParentPaymentSummaryTransactionTests {

    private static final String PASSWORD = "made-up-pass-1";

    /** Pickup and school share a longitude, so the distance is exactly 6.40 km. */
    private static final double PICKUP_LAT = 6.9271;
    private static final double PICKUP_LON = 79.8612;
    private static final double SCHOOL_LAT_6_40_KM = 6.9846565828;

    /** 6.40 km x LKR 1,200 x both trips. */
    private static final BigDecimal EXPECTED_FEE = new BigDecimal("7680.00");

    @Autowired private ParentPaymentQueryService parentPaymentQueryService;
    @Autowired private PaymentService paymentService;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private PaymentInvoiceRepository paymentInvoiceRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private DriverRepository driverRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStopRepository routeStopRepository;
    @Autowired private DriverPricingRepository driverPricingRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    /** Everything this class saved, so it can take it all away again. */
    private final List<User> createdUsers = new ArrayList<>();

    /**
     * Nothing rolls back here, so each test clears up after itself. Only the
     * tables this class writes to are emptied, and only the users it made are
     * deleted, so the admin account the application creates at startup is left
     * alone.
     */
    @AfterEach
    void clearUp() {
        paymentRepository.deleteAll();
        paymentInvoiceRepository.deleteAll();
        routeStopRepository.deleteAll();
        routeRepository.deleteAll();
        driverPricingRepository.deleteAll();
        vehicleRepository.deleteAll();
        driverRepository.deleteAll();
        studentRepository.deleteAll();
        userRepository.deleteAll(createdUsers);
        createdUsers.clear();
    }

    /**
     * The exact situation on the phone: a parent account with no children at
     * all. The invoice builder refuses, the refusal is swallowed, and the
     * summary must still commit and come back empty.
     */
    @Test
    void aParentWithNoChildrenGetsAnEmptySummaryAndTheTransactionStillCommits() {
        User parent = saveUser("no.children@example.com", Role.PARENT);

        PaymentSummaryResponse summary = parentPaymentQueryService.getSummary(parent.getId());

        assertThat(summary.outstanding()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(summary.currentInvoice()).isNull();
        assertThat(paymentInvoiceRepository.findAll()).isEmpty();
    }

    /**
     * The same, one step further in: the parent HAS a child, but that child has
     * no route yet. The per-child fee calculation is what refuses this time,
     * inside the invoice builder's own loop.
     */
    @Test
    void aParentWhoseChildHasNoRouteGetsAnEmptySummaryAndTheTransactionStillCommits() {
        User parent = saveUser("child.without.route@example.com", Role.PARENT);
        saveChild(parent);

        PaymentSummaryResponse summary = parentPaymentQueryService.getSummary(parent.getId());

        assertThat(summary.outstanding()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(summary.currentInvoice()).isNull();
        assertThat(paymentInvoiceRepository.findAll()).isEmpty();
    }

    /**
     * Asking twice in a row must stay clean. A single poisoned transaction
     * would show up here as well.
     */
    @Test
    void askingTwiceForAnEmptySummaryIsStillClean() {
        User parent = saveUser("asked.twice@example.com", Role.PARENT);

        assertThatCode(() -> {
            parentPaymentQueryService.getSummary(parent.getId());
            parentPaymentQueryService.getSummary(parent.getId());
        }).doesNotThrowAnyException();
    }

    /**
     * The other half of the fix: a parent who DOES have transport must get an
     * invoice that is really written to the database, not one that disappears
     * when the transaction ends.
     */
    @Test
    void aParentWithTransportGetsAnInvoiceThatIsActuallyCommitted() {
        User parent = saveUser("has.transport@example.com", Role.PARENT);
        seedTransportFor(parent);

        PaymentSummaryResponse summary = parentPaymentQueryService.getSummary(parent.getId());

        assertThat(summary.outstanding()).isEqualByComparingTo(EXPECTED_FEE);
        assertThat(summary.currentInvoice()).isNotNull();
        assertThat(summary.currentInvoice().lines()).hasSize(1);

        // Read it back outside that transaction: it must really be there.
        assertThat(paymentInvoiceRepository
                .findByParentIdAndBillingMonth(parent.getId(), YearMonth.now().atDay(1)))
                .isPresent();
    }

    /** A second ask must not bill the same parent twice. */
    @Test
    void aSecondAskDoesNotBillTheParentAgain() {
        User parent = saveUser("billed.once@example.com", Role.PARENT);
        seedTransportFor(parent);

        parentPaymentQueryService.getSummary(parent.getId());
        PaymentSummaryResponse second = parentPaymentQueryService.getSummary(parent.getId());

        assertThat(second.outstanding()).isEqualByComparingTo(EXPECTED_FEE);
        assertThat(paymentInvoiceRepository.findAll()).hasSize(1);
    }

    @Test
    void addingTransportAfterAnEmptySummaryBillsOnlyTheChildWithTransport() {
        User parent = saveUser("new.transport@example.com", Role.PARENT);
        saveChild(parent);
        assertThat(parentPaymentQueryService.getSummary(parent.getId()).currentInvoice()).isNull();

        seedTransportFor(parent);
        PaymentSummaryResponse summary = parentPaymentQueryService.getSummary(parent.getId());

        assertThat(summary.outstanding()).isEqualByComparingTo(EXPECTED_FEE);
        assertThat(summary.currentInvoice().lines()).hasSize(1);
        assertThat(paymentInvoiceRepository.findByParentIdAndBillingMonth(
                parent.getId(), YearMonth.now().atDay(1))).isPresent();
    }

    @Test
    void receiptIncludesParentAndLinesAfterPaymentCommits() {
        User parent = saveUser("receipt.commit@example.com", Role.PARENT);
        seedTransportFor(parent);
        var invoice = parentPaymentQueryService.getSummary(parent.getId()).currentInvoice();
        var payment = paymentService.payInvoice(parent.getId(), invoice.id(), PaymentMethod.CARD, false);

        var receipt = paymentService.getReceipt(parent.getId(), payment.getReference());

        assertThat(receipt.parentName()).isEqualTo(parent.getFullName());
        assertThat(receipt.invoice().lines()).hasSize(1);
        assertThat(receipt.invoice().amountPaid()).isEqualByComparingTo(EXPECTED_FEE);
    }

    // ---------- seeding ----------

    /** A child with no route and no driver: enough to be billed for nothing. */
    private Student saveChild(User parent) {
        return studentRepository.saveAndFlush(Student.builder()
                .fullName("Sanuli")
                .school("Visakha Vidyalaya")
                .grade("6")
                .pickupLatitude(PICKUP_LAT)
                .pickupLongitude(PICKUP_LON)
                .pickupAddress("Test pickup address")
                .dropoffLatitude(SCHOOL_LAT_6_40_KM)
                .dropoffLongitude(PICKUP_LON)
                .dropoffAddress("Visakha Vidyalaya")
                .parent(parent)
                .build());
    }

    /** A child, a verified driver with a van, an active PICKUP stop and a price. */
    private void seedTransportFor(User parent) {
        String tag = String.valueOf(parent.getId());
        Student child = saveChild(parent);

        User driverUser = saveUser("driver" + tag + "@example.com", Role.DRIVER);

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
                .pricePerKm(1200)
                .build());
    }

    private User saveUser(String email, Role role) {
        User user = userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test " + role)
                .phone("+94770000000")
                .role(role)
                .build());
        createdUsers.add(user);
        return user;
    }
}
