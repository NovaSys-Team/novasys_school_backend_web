package com.novasys.school.tracking;

import com.novasys.school.auth.service.JwtService;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.Trip;
import com.novasys.school.entity.User;
import com.novasys.school.entity.Vehicle;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.entity.enums.TripStatus;
import com.novasys.school.entity.enums.TripType;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.TripRepository;
import com.novasys.school.repository.UserRepository;
import com.novasys.school.repository.VehicleRepository;
import com.novasys.school.tracking.entity.Route;
import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.StopType;
import com.novasys.school.tracking.repository.BusLocationHistoryRepository;
import com.novasys.school.tracking.repository.GPSLocationRepository;
import com.novasys.school.tracking.repository.GeofenceEventRepository;
import com.novasys.school.tracking.repository.GeofenceRepository;
import com.novasys.school.tracking.repository.RouteRepository;
import com.novasys.school.tracking.repository.RouteStopRepository;
import com.novasys.school.tracking.service.GeofenceService;
import org.springframework.context.ApplicationContext;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One running morning trip with two children from different families, plus people who have nothing
 * to do with it: another verified driver and a parent whose child is not on the bus.
 */
class TrackingTestData {

    private final ApplicationContext context;
    private final JwtService jwtService;

    final User driverUser, otherDriverUser, amaraParent, binuParent, outsideParent, admin;
    final Driver driver, otherDriver;
    final Vehicle vehicle;
    final Student amara, binu, outsideChild;
    final Route route;
    final RouteStop amaraStop, binuStop;
    final Trip trip;

    TrackingTestData(ApplicationContext context) {
        this.context = context;
        this.jwtService = context.getBean(JwtService.class);

        driverUser = user("tracking.driver", Role.DRIVER);
        otherDriverUser = user("tracking.other.driver", Role.DRIVER);
        amaraParent = user("tracking.parent.a", Role.PARENT);
        binuParent = user("tracking.parent.b", Role.PARENT);
        outsideParent = user("tracking.parent.c", Role.PARENT);
        admin = user("tracking.admin", Role.ADMIN);

        driver = driver(driverUser, "TRACK-LIC-1");
        otherDriver = driver(otherDriverUser, "TRACK-LIC-2");
        vehicle = context.getBean(VehicleRepository.class).saveAndFlush(Vehicle.builder()
                .driver(driver).plateNumber("TRACK-0001").vehicleType("Van")
                .seatCapacity(10).availableSeats(8).build());

        amara = student("Amara", amaraParent, 6.9000, 79.8550);
        binu = student("Binu", binuParent, 6.9050, 79.8650);
        outsideChild = student("Outside", outsideParent, 6.9100, 79.8600);

        route = context.getBean(RouteRepository.class).saveAndFlush(Route.builder()
                .name("Tracking test route").driver(driver).vehicle(vehicle)
                .school("Royal College").schoolLatitude(6.9271).schoolLongitude(79.8612).build());
        amaraStop = stop(amara, 1);
        binuStop = stop(binu, 2);

        trip = context.getBean(TripRepository.class).saveAndFlush(Trip.builder()
                .driver(driver).vehicle(vehicle).route(route)
                .tripType(TripType.MORNING).tripStatus(TripStatus.ACTIVE)
                .tripDate(LocalDate.now()).startTime(LocalDateTime.now()).build());
    }

    String bearer(User user) {
        return "Bearer " + jwtService.createToken(user).token();
    }

    void setTripStatus(TripStatus status) {
        trip.setTripStatus(status);
        context.getBean(TripRepository.class).saveAndFlush(trip);
    }

    /** A GPS sample for the trip, taken now, as the driver's phone sends it. */
    String gpsBody(double latitude, double longitude) {
        return """
                {"tripId": %d, "latitude": %s, "longitude": %s, "accuracy": 10, "timestamp": "%s"}
                """.formatted(trip.getId(), latitude, longitude, LocalDateTime.now());
    }

    /** Removes every row again, for tests that cannot simply roll back. */
    void deleteAll() {
        context.getBean(GeofenceEventRepository.class).deleteAll();
        context.getBean(GPSLocationRepository.class).deleteAll();
        context.getBean(BusLocationHistoryRepository.class).deleteAll();
        context.getBean(GeofenceRepository.class).deleteAll();
        context.getBean(TripRepository.class).delete(trip);
        context.getBean(RouteStopRepository.class).deleteById(amaraStop.getId());
        context.getBean(RouteStopRepository.class).deleteById(binuStop.getId());
        context.getBean(RouteRepository.class).delete(route);
        for (Student s : new Student[] {amara, binu, outsideChild}) {
            context.getBean(StudentRepository.class).deleteById(s.getId());
        }
        context.getBean(VehicleRepository.class).delete(vehicle);
        for (Driver d : new Driver[] {driver, otherDriver}) {
            context.getBean(DriverRepository.class).delete(d);
        }
        for (User u : new User[] {driverUser, otherDriverUser, amaraParent, binuParent, outsideParent, admin}) {
            context.getBean(UserRepository.class).delete(u);
        }
    }

    private User user(String name, Role role) {
        return context.getBean(UserRepository.class).saveAndFlush(User.builder()
                .email(name + "@example.com").password("not-a-real-hash").fullName(name).role(role).build());
    }

    private Driver driver(User user, String licence) {
        return context.getBean(DriverRepository.class).saveAndFlush(Driver.builder()
                .user(user).licenseNumber(licence).verificationStatus(VerificationStatus.VERIFIED).build());
    }

    private Student student(String name, User parent, double lat, double lng) {
        return context.getBean(StudentRepository.class).saveAndFlush(Student.builder()
                .fullName(name).school("Royal College").grade("5").parent(parent)
                .pickupLatitude(lat).pickupLongitude(lng).pickupAddress(name + " home")
                .dropoffLatitude(6.9271).dropoffLongitude(79.8612).dropoffAddress("Royal College").build());
    }

    private RouteStop stop(Student student, int order) {
        RouteStop stop = context.getBean(RouteStopRepository.class).saveAndFlush(RouteStop.builder()
                .route(route).student(student).stopType(StopType.PICKUP).stopOrder(order)
                .latitude(student.getPickupLatitude()).longitude(student.getPickupLongitude())
                .address(student.getPickupAddress()).build());
        context.getBean(GeofenceService.class).createGeofenceForStop(stop.getId(), null, null);
        return stop;
    }
}
