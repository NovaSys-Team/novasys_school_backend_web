package com.novasys.school.tracking.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.tracking.dto.HomePointRequest;
import com.novasys.school.tracking.dto.HomePointResponse;
import com.novasys.school.tracking.entity.DriverHomePoint;
import com.novasys.school.tracking.exception.TrackingException;
import com.novasys.school.tracking.repository.DriverHomePointRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class HomePointService {

    private static final double MIN_LATITUDE = 5.9;
    private static final double MAX_LATITUDE = 9.9;
    private static final double MIN_LONGITUDE = 79.5;
    private static final double MAX_LONGITUDE = 81.9;

    private final DriverHomePointRepository homePointRepository;
    private final DriverRepository driverRepository;

    public HomePointService(DriverHomePointRepository homePointRepository,
                            DriverRepository driverRepository) {
        this.homePointRepository = homePointRepository;
        this.driverRepository = driverRepository;
    }

    @Transactional(readOnly = true)
    public HomePointResponse getHomePoint(Long userId) {
        Driver driver = getVerifiedDriver(userId);

        DriverHomePoint homePoint = homePointRepository.findByDriverId(driver.getId())
                .orElseThrow(() -> {
                    log.debug("No home point set for driver {}", driver.getId());
                    return new TrackingException("Home point not set yet.", HttpStatus.NOT_FOUND);
                });

        return HomePointResponse.from(homePoint);
    }

    @Transactional
    public HomePointResponse saveHomePoint(Long userId, HomePointRequest request) {
        Driver driver = getVerifiedDriver(userId);

        if (isOutsideSriLanka(request.latitude(), request.longitude())) {
            log.warn("Driver {} sent a home point outside Sri Lanka", driver.getId());
            throw new TrackingException("Home point must be inside Sri Lanka.", HttpStatus.BAD_REQUEST);
        }

        String address = request.address() == null ? null : request.address().trim();
        if (address != null && address.isEmpty()) {
            address = null;
        }

        DriverHomePoint homePoint = homePointRepository.findByDriverId(driver.getId())
                .orElseGet(() -> DriverHomePoint.builder().driver(driver).build());

        homePoint.setLatitude(request.latitude());
        homePoint.setLongitude(request.longitude());
        homePoint.setAddress(address);

        DriverHomePoint saved;
        try {
            saved = homePointRepository.saveAndFlush(homePoint);
        } catch (DataIntegrityViolationException e) {
            // Two saves raced: the unique driver_id constraint rejected the second insert.
            log.warn("Concurrent home point save for driver {}", driver.getId());
            throw new TrackingException("Home point was just saved. Please try again.", HttpStatus.CONFLICT);
        }

        log.info("Saved home point {} for driver {}", saved.getId(), driver.getId());
        return HomePointResponse.from(saved);
    }

    /** Null counts as outside, so a caller that skips @Valid gets a 400, not a NullPointerException. */
    private boolean isOutsideSriLanka(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            return true;
        }
        return latitude < MIN_LATITUDE || latitude > MAX_LATITUDE
                || longitude < MIN_LONGITUDE || longitude > MAX_LONGITUDE;
    }

    private Driver getVerifiedDriver(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> {
                    log.warn("No driver profile for user {}", userId);
                    return new TrackingException("Driver profile not found.", HttpStatus.NOT_FOUND);
                });

        if (driver.getVerificationStatus() != VerificationStatus.VERIFIED) {
            log.warn("Driver {} is {}, not VERIFIED", driver.getId(), driver.getVerificationStatus());
            throw new TrackingException("Complete verification first.", HttpStatus.FORBIDDEN);
        }

        return driver;
    }
}
