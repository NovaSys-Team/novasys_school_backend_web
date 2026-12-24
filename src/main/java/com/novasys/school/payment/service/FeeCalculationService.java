package com.novasys.school.payment.service;

import com.novasys.school.driver.entity.DriverPricing;
import com.novasys.school.driver.repository.DriverPricingRepository;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.payment.dto.FeeBreakdown;
import com.novasys.school.payment.entity.enums.TripOption;
import com.novasys.school.payment.exception.NoBillableTransportException;
import com.novasys.school.tracking.entity.Route;
import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.StopType;
import com.novasys.school.tracking.repository.RouteStopRepository;
import com.novasys.school.tracking.util.HaversineUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Works out one child's monthly transport fee.
 *
 * <pre>
 * monthly fee = round(distance_km  x  driver price per km  x  trip factor)
 * </pre>
 *
 * <p>The distance is the straight-line distance from the child's pickup point
 * to the school on their route. The rate is whatever that child's driver is
 * charging right now. The caller copies all of it onto the invoice line, so a
 * driver who later changes their price cannot rewrite an old invoice.
 */
@Service
public class FeeCalculationService {

    private static final BigDecimal METRES_PER_KM = new BigDecimal("1000");

    /** Distances are kept to 2 decimal places, as shown in the apps ("6.4 km"). */
    private static final int DISTANCE_SCALE = 2;

    /** Fees are whole rupees, then widened to match the DECIMAL(12,2) column. */
    private static final int WHOLE_RUPEES = 0;
    private static final int MONEY_SCALE = 2;

    private final RouteStopRepository routeStopRepository;
    private final DriverPricingRepository driverPricingRepository;

    public FeeCalculationService(RouteStopRepository routeStopRepository,
                                 DriverPricingRepository driverPricingRepository) {
        this.routeStopRepository = routeStopRepository;
        this.driverPricingRepository = driverPricingRepository;
    }

    /**
     * Calculates the monthly fee for one child.
     *
     * Missing transport can be skipped by the caller in the same transaction.
     *
     * @throws NoBillableTransportException if the child has no active route, or their
     *                          driver has not set a price yet
     */
    @Transactional(readOnly = true, noRollbackFor = NoBillableTransportException.class)
    public FeeBreakdown calculateFor(Student student,
                                     // TODO: trip option should come from the transport assignment
                                     //       once that module exists (Vishmi / Samani).
                                     TripOption tripOption) {

        // STEP 1 - find the child's driver, through their active pickup stop.
        RouteStop pickupStop = routeStopRepository.findByStudentId(student.getId()).stream()
                .filter(RouteStop::isActive)
                .filter(stop -> stop.getStopType() == StopType.PICKUP)
                .filter(stop -> stop.getRoute() != null && stop.getRoute().isActive())
                .findFirst()
                .orElseThrow(() -> new NoBillableTransportException(
                        "This child has no active transport route yet."));

        Route route = pickupStop.getRoute();
        Driver driver = route.getDriver();

        // STEP 2 - measure home to school. HaversineUtil returns METRES.
        double distanceMetres = HaversineUtil.calculateDistanceMetres(
                student.getPickupLatitude(), student.getPickupLongitude(),
                route.getSchoolLatitude(), route.getSchoolLongitude());

        BigDecimal distanceKm = BigDecimal.valueOf(distanceMetres)
                .divide(METRES_PER_KM, DISTANCE_SCALE, RoundingMode.HALF_UP);

        // STEP 3 - the price this driver is charging right now.
        DriverPricing pricing = driverPricingRepository
                .findByDriverId(driver.getId())
                .orElseThrow(() -> new NoBillableTransportException(
                        "This driver has not set a price per kilometre yet."));

        // The column is an Integer (Samani's driver module owns driver_pricing),
        // so it is widened here. The formula below is unchanged.
        BigDecimal ratePerKm = BigDecimal.valueOf(pricing.getPricePerKm());

        // STEP 4 - distance x rate x trip factor, rounded to whole rupees.
        BigDecimal amount = distanceKm
                .multiply(ratePerKm)
                .multiply(tripOption.getFactor())
                .setScale(WHOLE_RUPEES, RoundingMode.HALF_UP)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        // STEP 5 - hand back every value the invoice line needs to copy.
        return new FeeBreakdown(driver, distanceKm, ratePerKm, tripOption, amount);
    }
}
