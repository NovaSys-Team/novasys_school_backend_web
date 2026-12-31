package com.novasys.school.tracking.security;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.Trip;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.entity.enums.TripStatus;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.TripRepository;
import com.novasys.school.tracking.dto.GeofenceEventDTO;
import com.novasys.school.tracking.dto.RouteDTO;
import com.novasys.school.tracking.entity.Route;
import com.novasys.school.tracking.exception.TrackingException;
import com.novasys.school.tracking.repository.RouteRepository;
import com.novasys.school.tracking.repository.RouteStopRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * Decides who may see or change what in the tracking module. The caller always comes from the
 * login token, never from the request, so changing an id in a request gains nothing.
 *
 * <ul>
 *   <li>A driver (VERIFIED only) works with their own trips and route.</li>
 *   <li>A parent follows a trip only when their own child has a stop on its route, and is never
 *       shown another child's name, address or stop.</li>
 *   <li>An admin may use everything.</li>
 * </ul>
 *
 * <p>Someone else's trip, route or child gets exactly the same 404 as one that does not exist, so ids
 * cannot be probed. 403 is kept for what the caller already knows about themselves: the wrong account
 * type or a driver who is not verified.
 *
 * <p>Used by the REST controllers and by the WebSocket subscriptions, so both follow one set of rules.
 */
@Service
@Transactional(readOnly = true)
public class TrackingAccessService {

    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final DriverRepository driverRepository;
    private final StudentRepository studentRepository;

    public TrackingAccessService(TripRepository tripRepository,
                                 RouteRepository routeRepository,
                                 RouteStopRepository routeStopRepository,
                                 DriverRepository driverRepository,
                                 StudentRepository studentRepository) {
        this.tripRepository = tripRepository;
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.driverRepository = driverRepository;
        this.studentRepository = studentRepository;
    }

    /** The caller's own driver id. Only VERIFIED drivers may use tracking. */
    public Long requireVerifiedDriverId(AuthenticatedUser user) {
        Driver driver = driverRepository.findByUserId(user.id())
                .orElseThrow(() -> new TrackingException("Driver profile not found.", HttpStatus.NOT_FOUND));
        if (driver.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new TrackingException("Only verified drivers can use tracking.", HttpStatus.FORBIDDEN);
        }
        return driver.getId();
    }

    /** The trip's driver, a parent with a child on the trip's route, or an admin. */
    public void requireTripViewer(AuthenticatedUser user, Long tripId) {
        Trip trip = findTrip(tripId);
        boolean allowed = switch (user.role()) {
            case ADMIN -> true;
            case DRIVER -> trip.getDriver().getId().equals(requireVerifiedDriverId(user));
            case PARENT -> routeStopRepository.parentHasChildOnRoute(trip.getRoute().getId(), user.id());
        };
        if (!allowed) {
            throw tripNotFound(tripId);
        }
    }

    /**
     * May the caller see where the bus is now? Parents only while the trip is ACTIVE: afterwards
     * the last position is where the van parks, which is usually the driver's home.
     */
    public void requireLiveLocationViewer(AuthenticatedUser user, Long tripId) {
        requireTripViewer(user, tripId);
        if (user.role() == Role.PARENT && findTrip(tripId).getTripStatus() != TripStatus.ACTIVE) {
            throw new TrackingException("The bus can be followed only while the trip is running.",
                    HttpStatus.CONFLICT);
        }
    }

    /** The trip's own driver, or an admin. For data that covers every child on the trip. */
    public void requireTripDriver(AuthenticatedUser user, Long tripId) {
        Trip trip = findTrip(tripId);
        if (user.role() != Role.ADMIN && !isDriver(user, trip.getDriver())) {
            throw tripNotFound(tripId);
        }
    }

    /** The route's own driver, or an admin. */
    public void requireRouteDriver(AuthenticatedUser user, Long routeId) {
        Route route = routeRepository.findById(routeId)
                .orElseThrow(() -> routeNotFound(routeId));
        if (user.role() != Role.ADMIN && !isDriver(user, route.getDriver())) {
            throw routeNotFound(routeId);
        }
    }

    /** The driver with this driver id themselves, or an admin. */
    public void requireSameDriver(AuthenticatedUser user, Long driverId) {
        if (user.role() != Role.ADMIN
                && (user.role() != Role.DRIVER || !requireVerifiedDriverId(user).equals(driverId))) {
            throw notFound("No active route for driver " + driverId);
        }
    }

    /** The child's own parent, or an admin. An unknown child gets the same answer as someone else's. */
    public void requireParentOf(AuthenticatedUser user, Long studentId) {
        if (user.role() == Role.ADMIN) {
            return;
        }
        boolean ownChild = user.role() == Role.PARENT
                && studentRepository.findByIdAndParentId(studentId, user.id())
                        .filter(Student::isOnService)
                        .isPresent();
        if (!ownChild) {
            throw notFound("Student not found: " + studentId);
        }
    }

    /** For a parent, leaves only their own children's stops on the route; others see it unchanged. */
    public RouteDTO visibleTo(AuthenticatedUser user, RouteDTO route) {
        if (user.role() == Role.PARENT && route.getStops() != null) {
            Set<Long> ownStops = routeStopRepository.findStopIdsByParentId(user.id());
            route.setStops(route.getStops().stream()
                    .filter(stop -> ownStops.contains(stop.getId()))
                    .toList());
        }
        return route;
    }

    /** For a parent, leaves only the arrivals and departures at their own children's stops. */
    public List<GeofenceEventDTO> visibleTo(AuthenticatedUser user, List<GeofenceEventDTO> events) {
        if (user.role() != Role.PARENT) {
            return events;
        }
        Set<Long> ownStops = routeStopRepository.findStopIdsByParentId(user.id());
        return events.stream()
                .filter(event -> ownStops.contains(event.getRouteStopId()))
                .toList();
    }

    private boolean isDriver(AuthenticatedUser user, Driver driver) {
        return user.role() == Role.DRIVER && driver.getId().equals(requireVerifiedDriverId(user));
    }

    private Trip findTrip(Long tripId) {
        return tripRepository.findById(tripId)
                .orElseThrow(() -> tripNotFound(tripId));
    }

    private static TrackingException tripNotFound(Long tripId) {
        return notFound("Trip not found: " + tripId);
    }

    private static TrackingException routeNotFound(Long routeId) {
        return notFound("Active route not found: " + routeId);
    }

    private static TrackingException notFound(String message) {
        return new TrackingException(message, HttpStatus.NOT_FOUND);
    }
}
