package com.novasys.school.tracking.service;

import com.novasys.school.entity.Trip;
import com.novasys.school.repository.TripRepository;
import com.novasys.school.tracking.dto.GeofenceDTO;
import com.novasys.school.tracking.dto.GeofenceEventDTO;
import com.novasys.school.tracking.entity.Geofence;
import com.novasys.school.tracking.entity.GeofenceEvent;
import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.EventType;
import com.novasys.school.tracking.exception.TrackingException;
import com.novasys.school.tracking.repository.GeofenceEventRepository;
import com.novasys.school.tracking.repository.GeofenceRepository;
import com.novasys.school.tracking.repository.RouteStopRepository;
import com.novasys.school.tracking.repository.TripRouteModificationRepository;
import com.novasys.school.tracking.util.HaversineUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@Slf4j
public class GeofenceService {

    private static final int DEFAULT_ARRIVAL_RADIUS = 100;
    private static final int DEFAULT_DEPARTURE_RADIUS = 150;

    private final GeofenceRepository geofenceRepository;
    private final GeofenceEventRepository geofenceEventRepository;
    private final RouteStopRepository routeStopRepository;
    private final TripRepository tripRepository;
    private final TripRouteModificationRepository modificationRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public GeofenceService(GeofenceRepository geofenceRepository,
                           GeofenceEventRepository geofenceEventRepository,
                           RouteStopRepository routeStopRepository,
                           TripRepository tripRepository,
                           TripRouteModificationRepository modificationRepository,
                           SimpMessagingTemplate messagingTemplate) {
        this.geofenceRepository = geofenceRepository;
        this.geofenceEventRepository = geofenceEventRepository;
        this.routeStopRepository = routeStopRepository;
        this.tripRepository = tripRepository;
        this.modificationRepository = modificationRepository;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional
    public GeofenceDTO createGeofenceForStop(Long routeStopId,
                                              Integer arrivalRadius,
                                              Integer departureRadius) {
        RouteStop stop = routeStopRepository.findById(routeStopId)
                .orElseThrow(() -> new TrackingException(
                        "RouteStop not found: " + routeStopId, HttpStatus.NOT_FOUND));

        Optional<Geofence> existing = geofenceRepository.findByRouteStopId(routeStopId);
        if (existing.isPresent()) {
            throw new TrackingException(
                    "Geofence already exists for stop " + routeStopId, HttpStatus.CONFLICT);
        }

        Geofence geofence = Geofence.builder()
                .routeStop(stop)
                .latitude(stop.getLatitude())
                .longitude(stop.getLongitude())
                .arrivalRadiusMeters(arrivalRadius != null ? arrivalRadius : DEFAULT_ARRIVAL_RADIUS)
                .departureRadiusMeters(departureRadius != null ? departureRadius : DEFAULT_DEPARTURE_RADIUS)
                .build();

        Geofence saved = geofenceRepository.save(geofence);
        log.info("Geofence created for stop {} at ({}, {})",
                routeStopId, stop.getLatitude(), stop.getLongitude());
        return toDTO(saved);
    }

    @Transactional
    public List<GeofenceDTO> createGeofencesForRoute(Long routeId) {
        List<RouteStop> stops = routeStopRepository.findByRouteIdAndIsActiveTrueOrderByStopOrder(routeId);
        if (stops.isEmpty()) {
            throw new TrackingException(
                    "No active stops found for route " + routeId, HttpStatus.NOT_FOUND);
        }

        List<GeofenceDTO> created = new ArrayList<>();
        for (RouteStop stop : stops) {
            if (geofenceRepository.findByRouteStopId(stop.getId()).isPresent()) {
                log.debug("Geofence already exists for stop {}, skipping", stop.getId());
                continue;
            }

            Geofence geofence = Geofence.builder()
                    .routeStop(stop)
                    .latitude(stop.getLatitude())
                    .longitude(stop.getLongitude())
                    .arrivalRadiusMeters(DEFAULT_ARRIVAL_RADIUS)
                    .departureRadiusMeters(DEFAULT_DEPARTURE_RADIUS)
                    .build();
            created.add(toDTO(geofenceRepository.save(geofence)));
        }

        log.info("Created {} geofences for route {}", created.size(), routeId);
        return created;
    }

    @Transactional
    public List<GeofenceEventDTO> checkGeofences(Long tripId,
                                                  double busLatitude,
                                                  double busLongitude) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new TrackingException(
                        "Trip not found: " + tripId, HttpStatus.NOT_FOUND));

        Long routeId = trip.getRoute().getId();
        Set<Long> absentStudentIds = modificationRepository.findExcludedStudentIds(tripId);
        List<Geofence> geofences = geofenceRepository.findActiveByRouteId(routeId).stream()
                .filter(g -> !absentStudentIds.contains(g.getRouteStop().getStudent().getId()))
                .toList();

        List<GeofenceEventDTO> detectedEvents = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        for (Geofence geofence : geofences) {
            double distance = HaversineUtil.calculateDistanceMetres(
                    busLatitude, busLongitude,
                    geofence.getLatitude(), geofence.getLongitude());

            Optional<GeofenceEvent> lastEvent = geofenceEventRepository
                    .findTopByGeofenceIdAndTripIdOrderByTimestampDesc(geofence.getId(), tripId);

            EventType detectedType = null;

            if (distance <= geofence.getArrivalRadiusMeters()) {
                boolean alreadyArrived = lastEvent.isPresent()
                        && lastEvent.get().getEventType() == EventType.ARRIVAL;
                if (!alreadyArrived) {
                    detectedType = EventType.ARRIVAL;
                }
            } else if (distance > geofence.getDepartureRadiusMeters()) {
                boolean lastWasArrival = lastEvent.isPresent()
                        && lastEvent.get().getEventType() == EventType.ARRIVAL;
                if (lastWasArrival) {
                    detectedType = EventType.DEPARTURE;
                }
            }

            if (detectedType != null) {
                GeofenceEvent event = GeofenceEvent.builder()
                        .geofence(geofence)
                        .trip(trip)
                        .driver(trip.getDriver())
                        .eventType(detectedType)
                        .distanceMeters(distance)
                        .latitude(busLatitude)
                        .longitude(busLongitude)
                        .timestamp(now)
                        .build();

                GeofenceEvent saved = geofenceEventRepository.save(event);

                GeofenceEventDTO dto = toEventDTO(saved);
                detectedEvents.add(dto);

                String destination = "/topic/trips/" + tripId + "/geofence";
                messagingTemplate.convertAndSend(destination, dto);

                log.info("Geofence {} — trip={}, stop={}, distance={}m",
                        detectedType, tripId, geofence.getRouteStop().getId(), Math.round(distance));
            }
        }

        return detectedEvents;
    }

    @Transactional(readOnly = true)
    public List<GeofenceEventDTO> getGeofenceEvents(Long tripId) {
        tripRepository.findById(tripId)
                .orElseThrow(() -> new TrackingException(
                        "Trip not found: " + tripId, HttpStatus.NOT_FOUND));

        return geofenceEventRepository.findByTripIdOrderByTimestampDesc(tripId)
                .stream()
                .map(this::toEventDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<GeofenceDTO> getGeofencesByRoute(Long routeId) {
        return geofenceRepository.findActiveByRouteId(routeId)
                .stream()
                .map(this::toDTO)
                .toList();
    }

    @Transactional
    public GeofenceDTO updateGeofence(Long geofenceId,
                                       Integer arrivalRadius,
                                       Integer departureRadius) {
        Geofence geofence = geofenceRepository.findById(geofenceId)
                .orElseThrow(() -> new TrackingException(
                        "Geofence not found: " + geofenceId, HttpStatus.NOT_FOUND));

        if (arrivalRadius != null) {
            geofence.setArrivalRadiusMeters(arrivalRadius);
        }
        if (departureRadius != null) {
            geofence.setDepartureRadiusMeters(departureRadius);
        }

        Geofence saved = geofenceRepository.save(geofence);
        log.info("Geofence {} updated — arrival={}m, departure={}m",
                geofenceId, saved.getArrivalRadiusMeters(), saved.getDepartureRadiusMeters());
        return toDTO(saved);
    }

    @Transactional
    public void deactivateGeofence(Long geofenceId) {
        Geofence geofence = geofenceRepository.findById(geofenceId)
                .orElseThrow(() -> new TrackingException(
                        "Geofence not found: " + geofenceId, HttpStatus.NOT_FOUND));

        geofence.setActive(false);
        geofenceRepository.save(geofence);
        log.info("Geofence {} deactivated", geofenceId);
    }

    @Transactional
    public void deactivateGeofenceByStopId(Long routeStopId) {
        geofenceRepository.findByRouteStopId(routeStopId).ifPresent(geofence -> {
            geofence.setActive(false);
            geofenceRepository.save(geofence);
            log.info("Geofence for stop {} deactivated", routeStopId);
        });
    }

    private GeofenceDTO toDTO(Geofence g) {
        return GeofenceDTO.builder()
                .id(g.getId())
                .routeStopId(g.getRouteStop().getId())
                .latitude(g.getLatitude())
                .longitude(g.getLongitude())
                .arrivalRadiusMeters(g.getArrivalRadiusMeters())
                .departureRadiusMeters(g.getDepartureRadiusMeters())
                .isActive(g.isActive())
                .createdAt(g.getCreatedAt())
                .build();
    }

    private GeofenceEventDTO toEventDTO(GeofenceEvent e) {
        RouteStop stop = e.getGeofence().getRouteStop();
        return GeofenceEventDTO.builder()
                .id(e.getId())
                .geofenceId(e.getGeofence().getId())
                .tripId(e.getTrip().getId())
                .driverId(e.getDriver().getId())
                .routeStopId(stop.getId())
                .stopAddress(stop.getAddress())
                .eventType(e.getEventType())
                .distanceMeters(e.getDistanceMeters())
                .latitude(e.getLatitude())
                .longitude(e.getLongitude())
                .timestamp(e.getTimestamp())
                .createdAt(e.getCreatedAt())
                .build();
    }
}
