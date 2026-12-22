package com.novasys.school.tracking.service;

import com.novasys.school.entity.Trip;
import com.novasys.school.entity.enums.TripStatus;
import com.novasys.school.repository.TripRepository;
import com.novasys.school.tracking.dto.GPSLocationDTO;
import com.novasys.school.tracking.dto.LocationUpdateDTO;
import com.novasys.school.tracking.dto.TrackingStatusDTO;
import com.novasys.school.tracking.entity.BusLocationHistory;
import com.novasys.school.tracking.entity.GPSLocation;
import com.novasys.school.tracking.exception.GPSValidationException;
import com.novasys.school.tracking.exception.TrackingException;
import com.novasys.school.tracking.repository.BusLocationHistoryRepository;
import com.novasys.school.tracking.repository.GPSLocationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@Slf4j
public class TrackingService {

    private static final double MAX_ACCURACY_METRES = 100.0;
    private static final long MAX_STALENESS_SECONDS = 120;
    private static final long MAX_FUTURE_SECONDS = 30;
    private static final long LIVE_THRESHOLD_SECONDS = 30;

    private final GPSLocationRepository gpsLocationRepository;
    private final BusLocationHistoryRepository busLocationHistoryRepository;
    private final TripRepository tripRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final GeofenceService geofenceService;

    public TrackingService(GPSLocationRepository gpsLocationRepository,
                           BusLocationHistoryRepository busLocationHistoryRepository,
                           TripRepository tripRepository,
                           SimpMessagingTemplate messagingTemplate,
                           GeofenceService geofenceService) {
        this.gpsLocationRepository = gpsLocationRepository;
        this.busLocationHistoryRepository = busLocationHistoryRepository;
        this.tripRepository = tripRepository;
        this.messagingTemplate = messagingTemplate;
        this.geofenceService = geofenceService;
    }

    @Transactional
    public GPSLocation receiveGPSUpdate(GPSLocationDTO dto) {
        log.info("GPS update received — trip={}, driver={}, lat={}, lng={}",
                dto.getTripId(), dto.getDriverId(), dto.getLatitude(), dto.getLongitude());

        Trip trip = tripRepository.findById(dto.getTripId())
                .orElseThrow(() -> new TrackingException(
                        "Trip not found: " + dto.getTripId(), HttpStatus.NOT_FOUND));

        if (!trip.getDriver().getId().equals(dto.getDriverId())) {
            throw new TrackingException(
                    "Driver " + dto.getDriverId() + " does not own trip " + dto.getTripId(),
                    HttpStatus.FORBIDDEN);
        }

        if (trip.getTripStatus() != TripStatus.ACTIVE) {
            throw new TrackingException(
                    "Trip " + dto.getTripId() + " is not active (status: " + trip.getTripStatus() + ")",
                    HttpStatus.BAD_REQUEST);
        }

        boolean valid = validateGPSData(dto);

        GPSLocation gpsLocation = GPSLocation.builder()
                .trip(trip)
                .driver(trip.getDriver())
                .latitude(dto.getLatitude())
                .longitude(dto.getLongitude())
                .accuracy(dto.getAccuracy())
                .speed(dto.getSpeed())
                .heading(dto.getHeading())
                .timestamp(dto.getTimestamp())
                .isValid(valid)
                .build();

        GPSLocation saved = gpsLocationRepository.save(gpsLocation);

        if (valid) {
            BusLocationHistory history = BusLocationHistory.builder()
                    .trip(trip)
                    .driver(trip.getDriver())
                    .latitude(dto.getLatitude())
                    .longitude(dto.getLongitude())
                    .accuracy(dto.getAccuracy())
                    .speed(dto.getSpeed())
                    .recordedAt(dto.getTimestamp())
                    .build();
            busLocationHistoryRepository.save(history);

            LocationUpdateDTO update = LocationUpdateDTO.builder()
                    .tripId(dto.getTripId())
                    .latitude(dto.getLatitude())
                    .longitude(dto.getLongitude())
                    .speed(dto.getSpeed())
                    .heading(dto.getHeading())
                    .timestamp(dto.getTimestamp())
                    .isLive(true)
                    .build();
            broadcastLocation(dto.getTripId(), update);

            try {
                geofenceService.checkGeofences(dto.getTripId(),
                        dto.getLatitude(), dto.getLongitude());
            } catch (Exception e) {
                log.error("Geofence check failed for trip {} — GPS save unaffected",
                        dto.getTripId(), e);
            }
        }

        return saved;
    }

    boolean validateGPSData(GPSLocationDTO dto) {
        if (dto.getLatitude() == null || dto.getLongitude() == null || dto.getTimestamp() == null) {
            throw new GPSValidationException("latitude, longitude, and timestamp are required");
        }

        boolean valid = true;

        if (dto.getLatitude() < -90 || dto.getLatitude() > 90) {
            log.warn("GPS validation failed — latitude out of range: {}", dto.getLatitude());
            valid = false;
        }

        if (dto.getLongitude() < -180 || dto.getLongitude() > 180) {
            log.warn("GPS validation failed — longitude out of range: {}", dto.getLongitude());
            valid = false;
        }

        if (dto.getAccuracy() != null && dto.getAccuracy() > MAX_ACCURACY_METRES) {
            log.warn("GPS validation failed — accuracy {} exceeds {}m limit",
                    dto.getAccuracy(), MAX_ACCURACY_METRES);
            valid = false;
        }

        LocalDateTime now = LocalDateTime.now();
        long ageSeconds = Duration.between(dto.getTimestamp(), now).getSeconds();

        if (ageSeconds > MAX_STALENESS_SECONDS) {
            log.warn("GPS validation failed — sample is {}s old (max {}s)",
                    ageSeconds, MAX_STALENESS_SECONDS);
            valid = false;
        }

        if (ageSeconds < -MAX_FUTURE_SECONDS) {
            log.warn("GPS validation failed — sample is {}s in the future (max {}s)",
                    -ageSeconds, MAX_FUTURE_SECONDS);
            valid = false;
        }

        return valid;
    }

    @Transactional(readOnly = true)
    public LocationUpdateDTO getLatestLocation(Long tripId) {
        tripRepository.findById(tripId)
                .orElseThrow(() -> new TrackingException(
                        "Trip not found: " + tripId, HttpStatus.NOT_FOUND));

        Optional<GPSLocation> latest =
                gpsLocationRepository.findFirstByTripIdAndIsValidTrueOrderByTimestampDesc(tripId);
        if (latest.isEmpty()) {
            throw new TrackingException(
                    "No location data for trip " + tripId, HttpStatus.NOT_FOUND);
        }

        GPSLocation loc = latest.get();
        long ageSeconds = Duration.between(loc.getTimestamp(), LocalDateTime.now()).getSeconds();

        return LocationUpdateDTO.builder()
                .tripId(tripId)
                .latitude(loc.getLatitude())
                .longitude(loc.getLongitude())
                .speed(loc.getSpeed())
                .heading(loc.getHeading())
                .timestamp(loc.getTimestamp())
                .isLive(ageSeconds <= LIVE_THRESHOLD_SECONDS)
                .build();
    }

    @Transactional(readOnly = true)
    public List<GPSLocation> getLocationHistory(Long tripId,
                                                 LocalDateTime from,
                                                 LocalDateTime to) {
        tripRepository.findById(tripId)
                .orElseThrow(() -> new TrackingException(
                        "Trip not found: " + tripId, HttpStatus.NOT_FOUND));

        return gpsLocationRepository
                .findByTripIdAndTimestampBetweenOrderByTimestampAsc(tripId, from, to);
    }

    @Transactional(readOnly = true)
    public TrackingStatusDTO getTrackingStatus(Long tripId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new TrackingException(
                        "Trip not found: " + tripId, HttpStatus.NOT_FOUND));

        boolean isTracking = trip.getTripStatus() == TripStatus.ACTIVE;
        long totalPoints = gpsLocationRepository.countByTripIdAndIsValidTrue(tripId);

        Optional<GPSLocation> latest =
                gpsLocationRepository.findFirstByTripIdAndIsValidTrueOrderByTimestampDesc(tripId);
        LocalDateTime lastUpdate = latest.map(GPSLocation::getTimestamp).orElse(null);

        boolean isLive = false;
        Double avgSpeed = null;
        if (latest.isPresent()) {
            long age = Duration.between(latest.get().getTimestamp(), LocalDateTime.now()).getSeconds();
            isLive = age <= LIVE_THRESHOLD_SECONDS;
            avgSpeed = latest.get().getSpeed();
        }

        return TrackingStatusDTO.builder()
                .tripId(tripId)
                .isTracking(isTracking)
                .lastUpdateTime(lastUpdate)
                .totalPointsReceived(totalPoints)
                .averageSpeed(avgSpeed)
                .isLive(isLive)
                .build();
    }

    void broadcastLocation(Long tripId, LocationUpdateDTO update) {
        String destination = "/topic/trips/" + tripId + "/location";
        messagingTemplate.convertAndSend(destination, update);
        log.debug("Broadcast location to {} — lat={}, lng={}",
                destination, update.getLatitude(), update.getLongitude());
    }
}
