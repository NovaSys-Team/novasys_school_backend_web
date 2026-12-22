package com.novasys.school.tracking.service;

import com.novasys.school.entity.Student;
import com.novasys.school.entity.Trip;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.TripRepository;
import com.novasys.school.tracking.dto.RouteDTO;
import com.novasys.school.tracking.dto.RouteStopDTO;
import com.novasys.school.tracking.entity.Route;
import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.TripRouteModification;
import com.novasys.school.tracking.exception.TrackingException;
import com.novasys.school.tracking.repository.RouteStopRepository;
import com.novasys.school.tracking.repository.TripRouteModificationRepository;
import com.novasys.school.tracking.util.HaversineUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Slf4j
public class DynamicRouteService {

    private static final String EXCLUDED = "EXCLUDED";
    private static final String RESTORED = "RESTORED";
    private static final double AVERAGE_SPEED_KMH = 30.0;

    private final TripRepository tripRepository;
    private final StudentRepository studentRepository;
    private final RouteStopRepository routeStopRepository;
    private final TripRouteModificationRepository modificationRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final RouteService routeService;

    public DynamicRouteService(TripRepository tripRepository,
                                StudentRepository studentRepository,
                                RouteStopRepository routeStopRepository,
                                TripRouteModificationRepository modificationRepository,
                                SimpMessagingTemplate messagingTemplate,
                                RouteService routeService) {
        this.tripRepository = tripRepository;
        this.studentRepository = studentRepository;
        this.routeStopRepository = routeStopRepository;
        this.modificationRepository = modificationRepository;
        this.messagingTemplate = messagingTemplate;
        this.routeService = routeService;
    }

    @Transactional
    public RouteDTO handleStudentAbsence(Long tripId, Long studentId) {
        Trip trip = findTrip(tripId);
        Student student = findStudent(studentId);
        Route route = trip.getRoute();

        if (isCurrentlyExcluded(tripId, studentId)) {
            throw new TrackingException(
                    "Student " + studentId + " is already excluded from trip " + tripId,
                    HttpStatus.CONFLICT);
        }

        RouteStop stop = routeStopRepository
                .findByRouteIdAndStudentIdAndIsActiveTrue(route.getId(), studentId)
                .orElseThrow(() -> new TrackingException(
                        "No active stop for student " + studentId + " on route " + route.getId(),
                        HttpStatus.NOT_FOUND));

        TripRouteModification modification = TripRouteModification.builder()
                .trip(trip)
                .routeStop(stop)
                .student(student)
                .modificationType(EXCLUDED)
                .reason("Student absence")
                .build();
        modificationRepository.save(modification);

        log.info("Student {} excluded from trip {} — stop {} removed from active route",
                studentId, tripId, stop.getId());

        RouteDTO updatedRoute = getActiveRouteForTrip(tripId);
        broadcastRouteUpdate(tripId, updatedRoute);
        return updatedRoute;
    }

    @Transactional
    public RouteDTO handleStudentReturn(Long tripId, Long studentId) {
        Trip trip = findTrip(tripId);
        Student student = findStudent(studentId);

        if (!isCurrentlyExcluded(tripId, studentId)) {
            throw new TrackingException(
                    "Student " + studentId + " is not excluded from trip " + tripId,
                    HttpStatus.BAD_REQUEST);
        }

        Route route = trip.getRoute();
        RouteStop stop = routeStopRepository
                .findByRouteIdAndStudentIdAndIsActiveTrue(route.getId(), studentId)
                .orElseThrow(() -> new TrackingException(
                        "No active stop for student " + studentId + " on route " + route.getId(),
                        HttpStatus.NOT_FOUND));

        TripRouteModification restoration = TripRouteModification.builder()
                .trip(trip)
                .routeStop(stop)
                .student(student)
                .modificationType(RESTORED)
                .reason("Absence cancelled")
                .build();
        modificationRepository.save(restoration);

        log.info("Student {} restored to trip {} — stop {} back on active route",
                studentId, tripId, stop.getId());

        RouteDTO updatedRoute = getActiveRouteForTrip(tripId);
        broadcastRouteUpdate(tripId, updatedRoute);
        return updatedRoute;
    }

    @Transactional(readOnly = true)
    public RouteDTO getActiveRouteForTrip(Long tripId) {
        Trip trip = findTrip(tripId);
        Route route = trip.getRoute();

        Set<Long> excludedStudentIds = getExcludedStudentIds(tripId);

        List<RouteStop> allStops = routeStopRepository
                .findByRouteIdAndIsActiveTrueOrderByStopOrder(route.getId());
        List<RouteStop> activeStops = allStops.stream()
                .filter(s -> !excludedStudentIds.contains(s.getStudent().getId()))
                .toList();

        RouteDTO dto = recalculateRoute(route, activeStops);
        dto.setStops(activeStops.stream().map(routeService::toStopDTO).toList());
        return dto;
    }

    RouteDTO recalculateRoute(Route route, List<RouteStop> stops) {
        double totalMetres = 0;
        for (int i = 1; i < stops.size(); i++) {
            RouteStop prev = stops.get(i - 1);
            RouteStop curr = stops.get(i);
            totalMetres += HaversineUtil.calculateDistanceMetres(
                    prev.getLatitude(), prev.getLongitude(),
                    curr.getLatitude(), curr.getLongitude());
        }
        if (!stops.isEmpty()) {
            RouteStop last = stops.get(stops.size() - 1);
            totalMetres += HaversineUtil.calculateDistanceMetres(
                    last.getLatitude(), last.getLongitude(),
                    route.getSchoolLatitude(), route.getSchoolLongitude());
        }

        double totalKm = Math.round((totalMetres / 1000.0) * 100.0) / 100.0;
        int estimatedMinutes = (int) Math.ceil(totalKm / AVERAGE_SPEED_KMH * 60);

        return RouteDTO.builder()
                .id(route.getId())
                .name(route.getName())
                .driverId(route.getDriver().getId())
                .vehicleId(route.getVehicle().getId())
                .school(route.getSchool())
                .schoolLatitude(route.getSchoolLatitude())
                .schoolLongitude(route.getSchoolLongitude())
                .totalDistanceKm(totalKm)
                .estimatedDurationMinutes(estimatedMinutes)
                .isActive(route.isActive())
                .createdAt(route.getCreatedAt())
                .updatedAt(route.getUpdatedAt())
                .build();
    }

    private Set<Long> getExcludedStudentIds(Long tripId) {
        List<TripRouteModification> mods = modificationRepository.findByTripId(tripId);

        return mods.stream()
                .collect(Collectors.groupingBy(m -> m.getStudent().getId()))
                .entrySet().stream()
                .filter(entry -> {
                    TripRouteModification latest = entry.getValue().stream()
                            .reduce((a, b) -> a.getId() > b.getId() ? a : b)
                            .orElse(null);
                    return latest != null && EXCLUDED.equals(latest.getModificationType());
                })
                .map(java.util.Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    private boolean isCurrentlyExcluded(Long tripId, Long studentId) {
        return modificationRepository.findTopByTripIdAndStudentIdOrderByIdDesc(tripId, studentId)
                .map(m -> EXCLUDED.equals(m.getModificationType()))
                .orElse(false);
    }

    private void broadcastRouteUpdate(Long tripId, RouteDTO route) {
        String destination = "/topic/trips/" + tripId + "/route";
        messagingTemplate.convertAndSend(destination, route);
        log.debug("Broadcast route update to {}", destination);
    }

    private Trip findTrip(Long tripId) {
        return tripRepository.findById(tripId)
                .orElseThrow(() -> new TrackingException(
                        "Trip not found: " + tripId, HttpStatus.NOT_FOUND));
    }

    private Student findStudent(Long studentId) {
        return studentRepository.findById(studentId)
                .orElseThrow(() -> new TrackingException(
                        "Student not found: " + studentId, HttpStatus.NOT_FOUND));
    }
}
