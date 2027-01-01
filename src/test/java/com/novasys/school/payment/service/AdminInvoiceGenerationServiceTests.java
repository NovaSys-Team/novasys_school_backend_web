package com.novasys.school.payment.service;

import com.novasys.school.driver.entity.DriverPricing;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.Vehicle;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.dto.InvoiceGenerationResult;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.tracking.entity.Route;
import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.StopType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Feature 1 end to end against H2: an admin generates a whole month of invoices.
 *
 * <p>Every test takes a BASELINE run before creating its own fixtures and then
 * asserts the SECOND run as a delta. Other test classes roll their data back, but
 * a committed parent from anywhere else would otherwise shift an absolute count,
 * and these numbers are the point of the feature.
 */
@SpringBootTest
@Transactional
class AdminInvoiceGenerationServiceTests {

    private static final YearMonth MONTH = YearMonth.of(2026, 10);

    @Autowired private AdminInvoiceGenerationService service;
    @Autowired private EntityManager db;

    private final AtomicInteger unique = new AtomicInteger();

    @Test
    void generatingCreatesOneInvoicePerEligibleParent() {
        InvoiceGenerationResult baseline = baseline();
        User perera = parent("Perera");
        User fernando = parent("Fernando");
        childWithTransport(perera, "Sanuli");
        childWithTransport(fernando, "Kavin");
        db.flush();

        InvoiceGenerationResult result = service.generateForMonth(MONTH);

        assertThat(result.created()).isEqualTo(2);
        assertThat(result.noBillableTransport()).isEqualTo(baseline.noBillableTransport());
        assertThat(result.month()).isEqualTo(MONTH);
        assertThat(invoiceOf(perera)).get().satisfies(invoice -> {
            assertThat(invoice.getLines()).hasSize(1);
            assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PENDING);
            assertThat(invoice.getBillingMonth()).isEqualTo(MONTH.atDay(1));
            assertThat(invoice.getTotalAmount()).isGreaterThan(BigDecimal.ZERO);
        });
        assertThat(invoiceOf(fernando)).isPresent();
    }

    @Test
    void aParentWithTwoChildrenGetsOneInvoiceWithTwoLines() {
        baseline();
        User perera = parent("Perera");
        childWithTransport(perera, "Sanuli");
        childWithTransport(perera, "Kavin");
        db.flush();

        assertThat(service.generateForMonth(MONTH).created()).isEqualTo(1);
        assertThat(invoiceOf(perera)).get().satisfies(invoice ->
                assertThat(invoice.getLines()).extracting(line -> line.getStudent().getFullName())
                        .containsExactlyInAnyOrder("Sanuli", "Kavin"));
    }

    @Test
    void runningItTwiceCreatesNothingNew() {
        baseline();
        User perera = parent("Perera");
        User fernando = parent("Fernando");
        childWithTransport(perera, "Sanuli");
        childWithTransport(fernando, "Kavin");
        db.flush();

        InvoiceGenerationResult first = service.generateForMonth(MONTH);
        long afterFirstRun = invoiceCount();

        InvoiceGenerationResult second = service.generateForMonth(MONTH);

        assertThat(first.created()).isEqualTo(2);
        assertThat(second.created()).isZero();
        // The two created on the first run are now skipped, on top of whatever
        // the baseline run had already created or skipped.
        assertThat(second.skipped()).isEqualTo(first.skipped() + 2);
        assertThat(invoiceCount()).isEqualTo(afterFirstRun);
        assertThat(service.generateForMonth(MONTH).created()).isZero();
        assertThat(invoiceCount()).isEqualTo(afterFirstRun);
    }

    @Test
    void aParentWithNoTransportIsSkippedQuietlyAndCountedSeparately() {
        InvoiceGenerationResult baseline = baseline();
        User silva = parent("Silva");
        // On the service, but on no route at all.
        child(silva, "Nimal");
        db.flush();

        InvoiceGenerationResult result = service.generateForMonth(MONTH);

        assertThat(result.created()).isZero();
        assertThat(result.noBillableTransport()).isEqualTo(baseline.noBillableTransport() + 1);
        assertThat(invoiceOf(silva)).isEmpty();
    }

    @Test
    void aParentWhoseDriverHasSetNoPriceHasNoBillableTransport() {
        InvoiceGenerationResult baseline = baseline();
        User silva = parent("Silva");
        Student nimal = child(silva, "Nimal");
        routeFor(nimal, null);   // a real route, but the driver has no price per km
        db.flush();

        InvoiceGenerationResult result = service.generateForMonth(MONTH);

        assertThat(result.created()).isZero();
        assertThat(result.noBillableTransport()).isEqualTo(baseline.noBillableTransport() + 1);
        assertThat(invoiceOf(silva)).isEmpty();
    }

    @Test
    void aRemovedChildIsNotBilled() {
        baseline();
        User perera = parent("Perera");
        childWithTransport(perera, "Sanuli");
        // Removed children keep their route and their driver's price. Only the
        // soft-delete flag says they must not be billed again.
        Student kavin = childWithTransport(perera, "Kavin");
        kavin.setActive(false);
        db.flush();

        assertThat(service.generateForMonth(MONTH).created()).isEqualTo(1);
        assertThat(invoiceOf(perera)).get().satisfies(invoice ->
                assertThat(invoice.getLines()).extracting(line -> line.getStudent().getFullName())
                        .containsExactly("Sanuli"));
    }

    @Test
    void aParentWhoseOnlyChildWasRemovedIsNotInvoicedAtAll() {
        InvoiceGenerationResult baseline = baseline();
        User perera = parent("Perera");
        Student kavin = childWithTransport(perera, "Kavin");
        kavin.setActive(false);
        db.flush();

        InvoiceGenerationResult result = service.generateForMonth(MONTH);

        // Not billed, and not even a candidate - so not counted as "no transport".
        assertThat(result.created()).isZero();
        assertThat(result.noBillableTransport()).isEqualTo(baseline.noBillableTransport());
        assertThat(invoiceOf(perera)).isEmpty();
    }

    @Test
    void aChildWhoseActiveColumnIsNullIsStillBilled() {
        baseline();
        User perera = parent("Perera");
        Student sanuli = childWithTransport(perera, "Sanuli");
        sanuli.setActive(null);   // written before the column existed
        db.flush();

        assertThat(service.generateForMonth(MONTH).created()).isEqualTo(1);
        assertThat(invoiceOf(perera)).isPresent();
    }

    // ---------- month validation ----------

    @Test
    void aMonthFarInTheFutureIsRefused() {
        YearMonth tooFar = YearMonth.now().plusYears(1);
        assertThatThrownBy(() -> service.generateForMonth(tooFar))
                .isInstanceOfSatisfying(PaymentException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST))
                .hasMessageContaining("too far in the future");
    }

    @Test
    void nextMonthIsAllowedAndSoIsAPastMonth() {
        // Next month can be prepared in advance; older months can be backfilled.
        assertThat(service.generateForMonth(YearMonth.now()
                .plusMonths(AdminInvoiceGenerationService.MAX_MONTHS_AHEAD)).month())
                .isEqualTo(YearMonth.now().plusMonths(AdminInvoiceGenerationService.MAX_MONTHS_AHEAD));
        assertThat(service.generateForMonth(YearMonth.now().minusYears(1)).created()).isNotNegative();
    }

    @Test
    void aMissingMonthIsRefused() {
        assertThatThrownBy(() -> service.generateForMonth(null))
                .isInstanceOfSatisfying(PaymentException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST))
                .hasMessage(AdminInvoiceGenerationService.MONTH_REQUIRED);
    }

    // ---------- fixtures ----------

    /** Drains any parent that already existed, so later counts are this test's own. */
    private InvoiceGenerationResult baseline() {
        return service.generateForMonth(MONTH);
    }

    private Optional<PaymentInvoice> invoiceOf(User parent) {
        db.flush();
        return db.createQuery("""
                select distinct i from PaymentInvoice i left join fetch i.lines l left join fetch l.student
                where i.parent.id = :parentId and i.billingMonth = :month
                """, PaymentInvoice.class)
                .setParameter("parentId", parent.getId())
                .setParameter("month", MONTH.atDay(1))
                .getResultList().stream().findFirst();
    }

    private long invoiceCount() {
        db.flush();
        return db.createQuery("select count(i) from PaymentInvoice i where i.billingMonth = :month", Long.class)
                .setParameter("month", MONTH.atDay(1)).getSingleResult();
    }

    private User parent(String name) {
        return user(name, Role.PARENT);
    }

    private User user(String name, Role role) {
        User user = User.builder().fullName(name).role(role)
                .email("gen." + name.toLowerCase() + "." + unique.incrementAndGet() + "@example.com")
                .password("not-a-real-password").build();
        db.persist(user);
        return user;
    }

    /** A child on the service, with no transport assigned. */
    private Student child(User parent, String name) {
        Student student = Student.builder().parent(parent).fullName(name).grade("6").school("Royal College")
                .pickupAddress("Home").pickupLatitude(6.9000).pickupLongitude(79.8550)
                .dropoffAddress("School").dropoffLatitude(6.9271).dropoffLongitude(79.8612)
                .active(true).build();
        db.persist(student);
        return student;
    }

    /** A child on the service, on an active route whose driver charges per km. */
    private Student childWithTransport(User parent, String name) {
        Student student = child(parent, name);
        routeFor(student, 1000);
        return student;
    }

    /**
     * Gives one child their own driver, vehicle, route and pickup stop.
     *
     * @param pricePerKm the driver's price, or null to leave them with none
     */
    private void routeFor(Student student, Integer pricePerKm) {
        int n = unique.incrementAndGet();
        Driver driver = Driver.builder().user(user("Driver" + n, Role.DRIVER))
                .licenseNumber("GEN-LIC-" + n).build();
        db.persist(driver);
        Vehicle vehicle = Vehicle.builder().driver(driver).plateNumber("GEN-" + n)
                .vehicleType("Van").seatCapacity(10).availableSeats(8).build();
        db.persist(vehicle);
        Route route = Route.builder().name("Route " + n).driver(driver).vehicle(vehicle)
                .school("Royal College").schoolLatitude(6.9271).schoolLongitude(79.8612).build();
        db.persist(route);
        db.persist(RouteStop.builder().route(route).student(student).stopType(StopType.PICKUP)
                .latitude(student.getPickupLatitude()).longitude(student.getPickupLongitude())
                .address("Home").stopOrder(1).build());
        if (pricePerKm != null) {
            db.persist(DriverPricing.builder().driver(driver).pricePerKm(pricePerKm).build());
        }
    }
}
