package com.novasys.school.tracking.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.Vehicle;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.VehicleRepository;
import com.novasys.school.tracking.dto.RouteDTO;
import com.novasys.school.tracking.dto.RouteStopDTO;
import com.novasys.school.tracking.entity.Route;
import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.StopType;
import com.novasys.school.tracking.exception.TrackingException;
import com.novasys.school.tracking.repository.RouteRepository;
import com.novasys.school.tracking.repository.RouteStopRepository;
import com.novasys.school.tracking.util.HaversineUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
public class RouteService {

    private static final double AVERAGE_SPEED_KMH = 30.0;

    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final DriverRepository driverRepository;
    private final VehicleRepository vehicleRepository;
    private final StudentRepository studentRepository;
    private final GeofenceService geofenceService;

    public RouteService(RouteRepository routeRepository,
                        RouteStopRepository routeStopRepository,
                        DriverRepository driverRepository,
                        VehicleRepository vehicleRepository,
                        StudentRepository studentRepository,
                        GeofenceService geofenceService) {
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.driverRepository = driverRepository;
        this.vehicleRepository = vehicleRepository;
        this.studentRepository = studentRepository;
        this.geofenceService = geofenceService;
    }

    @Transactional
    public RouteDTO createRoute(Long driverId, Long vehicleId, String routeName,
                                 String school, double schoolLatitude,
                                 double schoolLongitude) {
        Driver driver = driverRepository.findById(driverId)
                .orElseThrow(() -> new TrackingException(
                        "Driver not found: " + driverId, HttpStatus.NOT_FOUND));
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new TrackingException(
                        "Vehicle not found: " + vehicleId, HttpStatus.NOT_FOUND));

        // One route serves both the morning and afternoon trips, so a driver has at most one active route.
        if (routeRepository.findByDriverIdAndIsActiveTrue(driverId).isPresent()) {
            throw new TrackingException(
                    "Driver " + driverId + " already has an active route", HttpStatus.CONFLICT);
        }

        Route route = Route.builder()
                .name(routeName)
                .driver(driver)
                .vehicle(vehicle)
                .school(school)
                .schoolLatitude(schoolLatitude)
                .schoolLongitude(schoolLongitude)
                .build();

        Route saved = routeRepository.save(route);
        log.info("Route created: id={}, name={}, driver={}", saved.getId(), routeName, driverId);
        return toDTO(saved, List.of());
    }

    @Transactional
    public RouteStopDTO addStopToRoute(Long routeId, Long studentId,
                                        double latitude, double longitude,
                                        String address, StopType stopType,
                                        int stopOrder) {
        Route route = findActiveRoute(routeId);
        Student student = studentRepository.findById(studentId)
                .orElseThrow(() -> new TrackingException(
                        "Student not found: " + studentId, HttpStatus.NOT_FOUND));

        RouteStop stop = RouteStop.builder()
                .route(route)
                .student(student)
                .latitude(latitude)
                .longitude(longitude)
                .address(address)
                .stopType(stopType)
                .stopOrder(stopOrder)
                .build();

        RouteStop saved = routeStopRepository.save(stop);
        log.info("Stop added to route {}: student={}, order={}", routeId, studentId, stopOrder);

        try {
            geofenceService.createGeofenceForStop(saved.getId(), null, null);
        } catch (Exception e) {
            log.error("Failed to create geofence for stop {} — stop saved without geofence",
                    saved.getId(), e);
        }

        return toStopDTO(saved);
    }

    @Transactional
    public RouteDTO buildRouteFromAssignments(Long routeId) {
        Route route = findActiveRoute(routeId);
        List<RouteStop> stops = routeStopRepository
                .findByRouteIdAndIsActiveTrueOrderByStopOrder(routeId);

        double totalMetres = calculateTotalDistance(stops,
                route.getSchoolLatitude(), route.getSchoolLongitude());
        double totalKm = totalMetres / 1000.0;
        int estimatedMinutes = (int) Math.ceil(totalKm / AVERAGE_SPEED_KMH * 60);

        route.setTotalDistanceKm(Math.round(totalKm * 100.0) / 100.0);
        route.setEstimatedDurationMinutes(estimatedMinutes);
        routeRepository.save(route);

        log.info("Route {} built: {} km, ~{} min, {} stops",
                routeId, route.getTotalDistanceKm(), estimatedMinutes, stops.size());
        return toDTO(route, stops);
    }

    @Transactional(readOnly = true)
    public RouteDTO getRouteById(Long routeId) {
        Route route = findActiveRoute(routeId);
        List<RouteStop> stops = routeStopRepository
                .findByRouteIdAndIsActiveTrueOrderByStopOrder(routeId);
        return toDTO(route, stops);
    }

    @Transactional(readOnly = true)
    public RouteDTO getRouteByDriver(Long driverId) {
        Route route = routeRepository.findByDriverIdAndIsActiveTrue(driverId)
                .orElseThrow(() -> new TrackingException(
                        "No active route for driver " + driverId, HttpStatus.NOT_FOUND));
        List<RouteStop> stops = routeStopRepository
                .findByRouteIdAndIsActiveTrueOrderByStopOrder(route.getId());
        return toDTO(route, stops);
    }

    @Transactional(readOnly = true)
    public List<RouteStopDTO> getRouteStops(Long routeId) {
        findActiveRoute(routeId);
        return routeStopRepository.findByRouteIdAndIsActiveTrueOrderByStopOrder(routeId)
                .stream()
                .map(this::toStopDTO)
                .toList();
    }

    @Transactional
    public RouteDTO updateStopOrder(Long routeId, List<Long> stopIdsInOrder) {
        Route route = findActiveRoute(routeId);

        Map<Long, RouteStop> activeStops = routeStopRepository.findByRouteIdAndIsActiveTrue(routeId)
                .stream()
                .collect(Collectors.toMap(RouteStop::getId, s -> s));
        if (stopIdsInOrder.size() != activeStops.size()
                || !new HashSet<>(stopIdsInOrder).equals(activeStops.keySet())) {
            throw new TrackingException(
                    "The list must contain each active stop of route " + routeId
                            + " exactly once: " + activeStops.keySet(),
                    HttpStatus.BAD_REQUEST);
        }

        for (int i = 0; i < stopIdsInOrder.size(); i++) {
            RouteStop stop = activeStops.get(stopIdsInOrder.get(i));
            stop.setStopOrder(i + 1);
            routeStopRepository.save(stop);
        }

        List<RouteStop> stops = routeStopRepository
                .findByRouteIdAndIsActiveTrueOrderByStopOrder(routeId);
        double totalMetres = calculateTotalDistance(stops,
                route.getSchoolLatitude(), route.getSchoolLongitude());
        double totalKm = totalMetres / 1000.0;

        route.setTotalDistanceKm(Math.round(totalKm * 100.0) / 100.0);
        route.setEstimatedDurationMinutes((int) Math.ceil(totalKm / AVERAGE_SPEED_KMH * 60));
        routeRepository.save(route);

        log.info("Route {} stops reordered, new distance: {} km", routeId, route.getTotalDistanceKm());
        return toDTO(route, stops);
    }

    @Transactional
    public void removeStopFromRoute(Long routeStopId) {
        RouteStop stop = routeStopRepository.findById(routeStopId)
                .orElseThrow(() -> new TrackingException(
                        "RouteStop not found: " + routeStopId, HttpStatus.NOT_FOUND));

        stop.setActive(false);
        routeStopRepository.save(stop);

        try {
            geofenceService.deactivateGeofenceByStopId(stop.getId());
        } catch (Exception e) {
            log.warn("No geofence found for stop {} to deactivate", routeStopId);
        }

        reorderStops(stop.getRoute().getId());
        recalculateDistance(stop.getRoute().getId());

        log.info("Stop {} removed from route {}", routeStopId, stop.getRoute().getId());
    }

    @Transactional
    public void deactivateRoute(Long routeId) {
        Route route = findActiveRoute(routeId);
        route.setActive(false);
        routeRepository.save(route);

        List<RouteStop> stops = routeStopRepository.findByRouteIdAndIsActiveTrue(routeId);
        for (RouteStop stop : stops) {
            stop.setActive(false);
            routeStopRepository.save(stop);
            try {
                geofenceService.deactivateGeofenceByStopId(stop.getId());
            } catch (Exception e) {
                log.warn("No geofence to deactivate for stop {}", stop.getId());
            }
        }

        log.info("Route {} deactivated with {} stops", routeId, stops.size());
    }

    private Route findActiveRoute(Long routeId) {
        return routeRepository.findByIdAndIsActiveTrue(routeId)
                .orElseThrow(() -> new TrackingException(
                        "Active route not found: " + routeId, HttpStatus.NOT_FOUND));
    }

    private double calculateTotalDistance(List<RouteStop> stops,
                                          double schoolLat, double schoolLng) {
        if (stops.isEmpty()) return 0;

        double total = 0;
        for (int i = 1; i < stops.size(); i++) {
            RouteStop prev = stops.get(i - 1);
            RouteStop curr = stops.get(i);
            total += HaversineUtil.calculateDistanceMetres(
                    prev.getLatitude(), prev.getLongitude(),
                    curr.getLatitude(), curr.getLongitude());
        }
        RouteStop last = stops.get(stops.size() - 1);
        total += HaversineUtil.calculateDistanceMetres(
                last.getLatitude(), last.getLongitude(), schoolLat, schoolLng);

        return total;
    }

    private void reorderStops(Long routeId) {
        List<RouteStop> active = routeStopRepository
                .findByRouteIdAndIsActiveTrueOrderByStopOrder(routeId);
        for (int i = 0; i < active.size(); i++) {
            active.get(i).setStopOrder(i + 1);
            routeStopRepository.save(active.get(i));
        }
    }

    private void recalculateDistance(Long routeId) {
        Route route = routeRepository.findById(routeId).orElse(null);
        if (route == null) return;

        List<RouteStop> stops = routeStopRepository
                .findByRouteIdAndIsActiveTrueOrderByStopOrder(routeId);
        double totalMetres = calculateTotalDistance(stops,
                route.getSchoolLatitude(), route.getSchoolLongitude());
        double totalKm = totalMetres / 1000.0;

        route.setTotalDistanceKm(Math.round(totalKm * 100.0) / 100.0);
        route.setEstimatedDurationMinutes((int) Math.ceil(totalKm / AVERAGE_SPEED_KMH * 60));
        routeRepository.save(route);
    }

    RouteDTO toDTO(Route r, List<RouteStop> stops) {
        return RouteDTO.builder()
                .id(r.getId())
                .name(r.getName())
                .driverId(r.getDriver().getId())
                .vehicleId(r.getVehicle().getId())
                .school(r.getSchool())
                .schoolLatitude(r.getSchoolLatitude())
                .schoolLongitude(r.getSchoolLongitude())
                .totalDistanceKm(r.getTotalDistanceKm())
                .estimatedDurationMinutes(r.getEstimatedDurationMinutes())
                .isActive(r.isActive())
                .createdAt(r.getCreatedAt())
                .updatedAt(r.getUpdatedAt())
                .stops(stops.stream().map(this::toStopDTO).toList())
                .build();
    }

    RouteStopDTO toStopDTO(RouteStop s) {
        return RouteStopDTO.builder()
                .id(s.getId())
                .routeId(s.getRoute().getId())
                .studentId(s.getStudent().getId())
                .studentName(s.getStudent().getFullName())
                .stopType(s.getStopType())
                .latitude(s.getLatitude())
                .longitude(s.getLongitude())
                .address(s.getAddress())
                .stopOrder(s.getStopOrder())
                .isActive(s.isActive())
                .build();
    }
}
