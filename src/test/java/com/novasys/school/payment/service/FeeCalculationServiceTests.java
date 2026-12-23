package com.novasys.school.payment.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.dto.FeeBreakdown;
import com.novasys.school.payment.entity.DriverPricing;
import com.novasys.school.payment.entity.enums.TripOption;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.DriverPricingRepository;
import com.novasys.school.tracking.entity.Route;
import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.StopType;
import com.novasys.school.tracking.repository.RouteStopRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FeeCalculationServiceTests {

    private static final Long STUDENT_ID = 11L;
    private static final Long DRIVER_ID = 22L;

    /**
     * The pickup point and the school sit on the SAME line of longitude. With no
     * change in longitude the Haversine formula reduces exactly to
     * {@code earthRadius x deltaLatitude}, so a latitude offset gives an exact,
     * repeatable distance with no dependence on where on Earth the points are.
     *
     * <p>Offset in degrees = (metres / 6_371_000) x 180 / pi.
     */
    private static final double PICKUP_LAT = 6.9271;
    private static final double PICKUP_LON = 79.8612;

    /** 6.9271 + 0.0575565828 degrees = 6400 m due north = 6.40 km. */
    private static final double SCHOOL_LAT_FOR_6_40_KM = 6.9846565828;

    /** 6.9271 + 0.0701470853 degrees = 7800 m due north = 7.80 km. */
    private static final double SCHOOL_LAT_FOR_7_80_KM = 6.9972470853;

    private final RouteStopRepository routeStopRepository = mock(RouteStopRepository.class);
    private final DriverPricingRepository driverPricingRepository = mock(DriverPricingRepository.class);

    private final FeeCalculationService service =
            new FeeCalculationService(routeStopRepository, driverPricingRepository);

    // ---------- (a) 6.4 km, price 1200, BOTH_TRIPS -> 7680.00 ----------

    @Test
    void bothTripsOverSixPointFourKilometresAtTwelveHundredCostsSevenThousandSixHundredAndEighty() {
        givenActivePickupStopAtSchoolLatitude(SCHOOL_LAT_FOR_6_40_KM);
        givenDriverPrice("1200.00");

        FeeBreakdown fee = service.calculateFor(student(), TripOption.BOTH_TRIPS);

        assertThat(fee.distanceKm()).isEqualByComparingTo("6.40");
        assertThat(fee.ratePerKm()).isEqualByComparingTo("1200.00");
        assertThat(fee.tripOption()).isEqualTo(TripOption.BOTH_TRIPS);
        assertThat(fee.driver().getId()).isEqualTo(DRIVER_ID);
        assertThat(fee.amount()).isEqualByComparingTo("7680.00");
        assertThat(fee.amount().scale()).isEqualTo(2);
    }

    // ---------- (b) 7.8 km, price 1200, MORNING -> 5616.00 ----------

    @Test
    void morningOnlyOverSevenPointEightKilometresCostsSixtyPercentOfTheFullFee() {
        givenActivePickupStopAtSchoolLatitude(SCHOOL_LAT_FOR_7_80_KM);
        givenDriverPrice("1200.00");

        FeeBreakdown fee = service.calculateFor(student(), TripOption.MORNING);

        assertThat(fee.distanceKm()).isEqualByComparingTo("7.80");
        assertThat(fee.amount()).isEqualByComparingTo("5616.00");
    }

    // ---------- (c) 7.8 km, price 1200, AFTERNOON -> 5616.00 ----------

    @Test
    void afternoonOnlyCostsExactlyTheSameAsMorningOnly() {
        givenActivePickupStopAtSchoolLatitude(SCHOOL_LAT_FOR_7_80_KM);
        givenDriverPrice("1200.00");

        FeeBreakdown fee = service.calculateFor(student(), TripOption.AFTERNOON);

        assertThat(fee.distanceKm()).isEqualByComparingTo("7.80");
        assertThat(fee.amount()).isEqualByComparingTo("5616.00");
    }

    // ---------- (d) no active pickup route stop -> PaymentException ----------

    @Test
    void aChildWithNoRouteStopAtAllIsRefused() {
        when(routeStopRepository.findByStudentId(STUDENT_ID)).thenReturn(List.of());

        assertThatThrownBy(() -> service.calculateFor(student(), TripOption.BOTH_TRIPS))
                .isInstanceOf(PaymentException.class)
                .hasMessage("This child has no active transport route yet.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
    }

    @Test
    void anInactiveStopADropoffStopOrAnInactiveRouteAllCountAsNoRoute() {
        RouteStop inactiveStop = routeStop(StopType.PICKUP, false, activeRoute(SCHOOL_LAT_FOR_6_40_KM, true));
        RouteStop dropoffStop = routeStop(StopType.DROPOFF, true, activeRoute(SCHOOL_LAT_FOR_6_40_KM, true));
        RouteStop onDeadRoute = routeStop(StopType.PICKUP, true, activeRoute(SCHOOL_LAT_FOR_6_40_KM, false));

        when(routeStopRepository.findByStudentId(STUDENT_ID))
                .thenReturn(List.of(inactiveStop, dropoffStop, onDeadRoute));

        assertThatThrownBy(() -> service.calculateFor(student(), TripOption.BOTH_TRIPS))
                .isInstanceOf(PaymentException.class)
                .hasMessage("This child has no active transport route yet.");
    }

    // ---------- (e) driver has no pricing row -> PaymentException ----------

    @Test
    void aDriverWhoHasNotSetAPriceYetIsRefused() {
        givenActivePickupStopAtSchoolLatitude(SCHOOL_LAT_FOR_6_40_KM);
        when(driverPricingRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID))
                .thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> service.calculateFor(student(), TripOption.BOTH_TRIPS))
                .isInstanceOf(PaymentException.class)
                .hasMessage("This driver has not set a price per kilometre yet.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
    }

    // ---------- fixtures ----------

    private void givenActivePickupStopAtSchoolLatitude(double schoolLatitude) {
        when(routeStopRepository.findByStudentId(STUDENT_ID)).thenReturn(
                List.of(routeStop(StopType.PICKUP, true, activeRoute(schoolLatitude, true))));
    }

    private void givenDriverPrice(String pricePerKm) {
        when(driverPricingRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID))
                .thenReturn(java.util.Optional.of(DriverPricing.builder()
                        .id(1L)
                        .driver(driver())
                        .pricePerKm(new BigDecimal(pricePerKm))
                        .effectiveFrom(LocalDate.of(2026, 10, 1))
                        .isActive(true)
                        .build()));
    }

    private static Student student() {
        return Student.builder()
                .id(STUDENT_ID)
                .fullName("Sanuli")
                .school("Visakha Vidyalaya")
                .grade("6")
                .pickupLatitude(PICKUP_LAT)
                .pickupLongitude(PICKUP_LON)
                .pickupAddress("Test pickup address")
                .dropoffLatitude(PICKUP_LAT)
                .dropoffLongitude(PICKUP_LON)
                .dropoffAddress("Test dropoff address")
                .parent(User.builder().id(5L).email("test.parent@example.com").role(Role.PARENT).build())
                .build();
    }

    private static Driver driver() {
        return Driver.builder()
                .id(DRIVER_ID)
                .user(User.builder().id(6L).email("test.driver@example.com").role(Role.DRIVER).build())
                .licenseNumber("TEST-LICENCE-1")
                .build();
    }

    private static Route activeRoute(double schoolLatitude, boolean active) {
        return Route.builder()
                .id(33L)
                .name("Test route")
                .driver(driver())
                .school("Visakha Vidyalaya")
                .schoolLatitude(schoolLatitude)
                .schoolLongitude(PICKUP_LON)
                .isActive(active)
                .build();
    }

    private static RouteStop routeStop(StopType stopType, boolean active, Route route) {
        return RouteStop.builder()
                .id(44L)
                .route(route)
                .stopType(stopType)
                .latitude(PICKUP_LAT)
                .longitude(PICKUP_LON)
                .address("Test pickup address")
                .stopOrder(1)
                .isActive(active)
                .build();
    }
}
