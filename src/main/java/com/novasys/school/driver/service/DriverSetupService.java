package com.novasys.school.driver.service;

import com.novasys.school.driver.dto.*;
import com.novasys.school.driver.entity.DriverPricing;
import com.novasys.school.driver.entity.DriverSchool;
import com.novasys.school.driver.entity.DriverServiceArea;
import com.novasys.school.driver.exception.DriverException;
import com.novasys.school.driver.repository.DriverPricingRepository;
import com.novasys.school.driver.repository.DriverSchoolRepository;
import com.novasys.school.driver.repository.DriverServiceAreaRepository;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.VehicleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class DriverSetupService {

    private final DriverRepository driverRepository;
    private final VehicleRepository vehicleRepository;
    private final DriverPricingRepository pricingRepository;
    private final DriverSchoolRepository schoolRepository;
    private final DriverServiceAreaRepository areaRepository;

    public DriverSetupService(DriverRepository driverRepository,
                              VehicleRepository vehicleRepository,
                              DriverPricingRepository pricingRepository,
                              DriverSchoolRepository schoolRepository,
                              DriverServiceAreaRepository areaRepository) {
        this.driverRepository = driverRepository;
        this.vehicleRepository = vehicleRepository;
        this.pricingRepository = pricingRepository;
        this.schoolRepository = schoolRepository;
        this.areaRepository = areaRepository;
    }

    // --- Pricing ---

    @Transactional
    public PricingResponse setPricing(Long userId, PricingRequest request) {
        Driver driver = getVerifiedDriver(userId);
        DriverPricing pricing = pricingRepository.findByDriverId(driver.getId())
                .orElseGet(() -> DriverPricing.builder().driver(driver).build());
        pricing.setPricePerKm(request.pricePerKm());
        pricing = pricingRepository.save(pricing);
        return toPricingResponse(pricing);
    }

    @Transactional(readOnly = true)
    public PricingResponse getPricing(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new DriverException("Driver profile not found.", HttpStatus.NOT_FOUND));
        return pricingRepository.findByDriverId(driver.getId())
                .map(this::toPricingResponse)
                .orElse(null);
    }

    // --- Schools ---

    @Transactional
    public SchoolResponse addSchool(Long userId, SchoolRequest request) {
        Driver driver = getVerifiedDriver(userId);
        String name = request.schoolName().trim();
        if (schoolRepository.existsByDriverIdAndSchoolName(driver.getId(), name)) {
            throw new DriverException("School already added.", HttpStatus.CONFLICT);
        }
        DriverSchool school = DriverSchool.builder()
                .driver(driver)
                .schoolName(name)
                .arriveAt(request.arriveAt().trim())
                .leaveAt(request.leaveAt().trim())
                .build();
        school = schoolRepository.save(school);
        return toSchoolResponse(school);
    }

    @Transactional
    public void removeSchool(Long userId, Long schoolId) {
        Driver driver = getVerifiedDriver(userId);
        DriverSchool school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new DriverException("School not found.", HttpStatus.NOT_FOUND));
        if (!school.getDriver().getId().equals(driver.getId())) {
            throw new DriverException("School does not belong to this driver.", HttpStatus.FORBIDDEN);
        }
        schoolRepository.delete(school);
    }

    @Transactional(readOnly = true)
    public List<SchoolResponse> getSchools(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new DriverException("Driver profile not found.", HttpStatus.NOT_FOUND));
        return schoolRepository.findByDriverId(driver.getId()).stream()
                .map(this::toSchoolResponse)
                .toList();
    }

    // --- Service areas ---

    @Transactional
    public String addArea(Long userId, AreaRequest request) {
        Driver driver = getVerifiedDriver(userId);
        String name = request.areaName().trim();
        if (areaRepository.existsByDriverIdAndAreaName(driver.getId(), name)) {
            throw new DriverException("Area already added.", HttpStatus.CONFLICT);
        }
        DriverServiceArea area = DriverServiceArea.builder()
                .driver(driver)
                .areaName(name)
                .build();
        areaRepository.save(area);
        return name;
    }

    @Transactional
    public void removeArea(Long userId, String areaName) {
        Driver driver = getVerifiedDriver(userId);
        long removed = areaRepository.deleteByDriverIdAndAreaName(driver.getId(), areaName);
        if (removed == 0) {
            throw new DriverException("Area not found.", HttpStatus.NOT_FOUND);
        }
    }

    @Transactional(readOnly = true)
    public List<String> getAreas(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new DriverException("Driver profile not found.", HttpStatus.NOT_FOUND));
        return areaRepository.findByDriverId(driver.getId()).stream()
                .map(DriverServiceArea::getAreaName)
                .toList();
    }

    // --- Setup completion ---

    @Transactional(readOnly = true)
    public SetupStatusResponse getSetupStatus(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new DriverException("Driver profile not found.", HttpStatus.NOT_FOUND));
        return buildStatus(driver);
    }

    @Transactional
    public SetupStatusResponse completeSetup(Long userId) {
        Driver driver = getVerifiedDriver(userId);
        SetupStatusResponse status = buildStatus(driver);

        List<String> missing = new ArrayList<>();
        if (!status.profileCompleted()) missing.add("profile");
        if (!status.vehicleCompleted()) missing.add("vehicle");
        if (!status.pricingCompleted()) missing.add("pricing");
        if (!status.schoolsCompleted()) missing.add("schools");
        if (!status.areasCompleted()) missing.add("areas");
        if (!missing.isEmpty()) {
            throw new DriverException("Setup incomplete: " + String.join(", ", missing),
                    HttpStatus.BAD_REQUEST);
        }

        driver.setSetupCompleted(true);
        return buildStatus(driver);
    }

    // --- Helpers ---

    private Driver getVerifiedDriver(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new DriverException("Driver profile not found.", HttpStatus.NOT_FOUND));
        if (driver.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new DriverException("Complete verification first.", HttpStatus.FORBIDDEN);
        }
        return driver;
    }

    private SetupStatusResponse buildStatus(Driver driver) {
        boolean profileDone = driver.isProfileCompleted();
        boolean vehicleDone = vehicleRepository.findByDriverId(driver.getId()).isPresent();
        boolean pricingDone = pricingRepository.findByDriverId(driver.getId()).isPresent();
        boolean schoolsDone = !schoolRepository.findByDriverId(driver.getId()).isEmpty();
        boolean areasDone = !areaRepository.findByDriverId(driver.getId()).isEmpty();
        return new SetupStatusResponse(
                profileDone,
                vehicleDone,
                pricingDone,
                schoolsDone,
                areasDone,
                driver.isSetupCompleted()
        );
    }

    private PricingResponse toPricingResponse(DriverPricing pricing) {
        return new PricingResponse(pricing.getId(), pricing.getPricePerKm(), pricing.getUpdatedAt());
    }

    private SchoolResponse toSchoolResponse(DriverSchool school) {
        return new SchoolResponse(
                school.getId(),
                school.getSchoolName(),
                school.getArriveAt(),
                school.getLeaveAt()
        );
    }
}
