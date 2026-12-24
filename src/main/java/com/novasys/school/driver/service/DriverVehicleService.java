package com.novasys.school.driver.service;

import com.novasys.school.driver.dto.VehicleResponse;
import com.novasys.school.driver.dto.VehicleResponse.VehiclePhotoInfo;
import com.novasys.school.driver.dto.VehicleSetupRequest;
import com.novasys.school.driver.entity.VehiclePhoto;
import com.novasys.school.driver.exception.DriverException;
import com.novasys.school.driver.repository.VehiclePhotoRepository;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Vehicle;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.VehicleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class DriverVehicleService {

    private static final Logger log = LoggerFactory.getLogger(DriverVehicleService.class);

    private static final Set<String> ALLOWED_PHOTO_LABELS = Set.of("FRONT", "SIDE", "INSIDE", "PLATE");

    private final VehicleRepository vehicleRepository;
    private final VehiclePhotoRepository vehiclePhotoRepository;
    private final DriverRepository driverRepository;
    private final Path photosRoot;

    public DriverVehicleService(VehicleRepository vehicleRepository,
                                VehiclePhotoRepository vehiclePhotoRepository,
                                DriverRepository driverRepository,
                                @Value("${novasys.uploads.vehicle-photos:uploads/vehicle-photos}") String photosRoot) {
        this.vehicleRepository = vehicleRepository;
        this.vehiclePhotoRepository = vehiclePhotoRepository;
        this.driverRepository = driverRepository;
        this.photosRoot = Paths.get(photosRoot).toAbsolutePath();
    }

    @Transactional
    public VehicleResponse setupVehicle(Long userId, VehicleSetupRequest request) {
        Driver driver = getVerifiedDriver(userId);

        String vehicleType = driver.getSubmittedVehicleType();
        if (vehicleType == null || vehicleType.isBlank()) {
            throw new DriverException("Vehicle type missing on driver; complete D01 verification.",
                    HttpStatus.BAD_REQUEST);
        }

        Optional<Vehicle> existing = vehicleRepository.findByDriverId(driver.getId());
        Vehicle vehicle;
        if (existing.isPresent()) {
            final Vehicle current = existing.get();
            vehicle = current;
            // If plate changes, make sure no other vehicle has it.
            if (!current.getPlateNumber().equalsIgnoreCase(request.plateNumber())) {
                vehicleRepository.findByPlateNumber(request.plateNumber())
                        .filter(v -> !v.getId().equals(current.getId()))
                        .ifPresent(v -> {
                            throw new DriverException("Plate number already in use.", HttpStatus.CONFLICT);
                        });
            }
            // Adjusting seatCapacity also adjusts availableSeats by the same delta,
            // so existing bookings stay in range.
            int oldCap = vehicle.getSeatCapacity() == null ? 0 : vehicle.getSeatCapacity();
            int newCap = request.seatCapacity();
            int oldAvail = vehicle.getAvailableSeats() == null ? oldCap : vehicle.getAvailableSeats();
            int newAvail = Math.max(0, Math.min(newCap, oldAvail + (newCap - oldCap)));
            vehicle.setSeatCapacity(newCap);
            vehicle.setAvailableSeats(newAvail);
        } else {
            if (vehicleRepository.existsByPlateNumber(request.plateNumber())) {
                throw new DriverException("Plate number already in use.", HttpStatus.CONFLICT);
            }
            vehicle = Vehicle.builder()
                    .driver(driver)
                    .plateNumber(request.plateNumber())
                    .vehicleType(vehicleType)
                    .seatCapacity(request.seatCapacity())
                    .availableSeats(request.seatCapacity())
                    .build();
        }

        vehicle.setPlateNumber(request.plateNumber());
        vehicle.setMake(request.make());
        vehicle.setModel(request.model());
        vehicle.setYear(request.year());
        vehicle.setColor(request.color());
        vehicle.setAcAvailable(request.acAvailable());
        vehicle.setFemaleAttendant(request.femaleAttendant());

        vehicle = vehicleRepository.save(vehicle);
        return toResponse(vehicle);
    }

    @Transactional(readOnly = true)
    public VehicleResponse getVehicle(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new DriverException("Driver profile not found.", HttpStatus.NOT_FOUND));
        Vehicle vehicle = vehicleRepository.findByDriverId(driver.getId())
                .orElseThrow(() -> new DriverException("Vehicle not set up yet.", HttpStatus.NOT_FOUND));
        return toResponse(vehicle);
    }

    @Transactional
    public VehiclePhotoInfo uploadVehiclePhoto(Long userId, String rawLabel, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new DriverException("File is required.", HttpStatus.BAD_REQUEST);
        }
        String label = rawLabel == null ? "" : rawLabel.trim().toUpperCase();
        if (!ALLOWED_PHOTO_LABELS.contains(label)) {
            throw new DriverException("Photo label must be FRONT, SIDE, INSIDE or PLATE.",
                    HttpStatus.BAD_REQUEST);
        }

        Driver driver = getVerifiedDriver(userId);
        Vehicle vehicle = vehicleRepository.findByDriverId(driver.getId())
                .orElseThrow(() -> new DriverException("Set up vehicle first.", HttpStatus.NOT_FOUND));

        String originalName = Optional.ofNullable(file.getOriginalFilename()).orElse("photo");
        String extension = extractExtension(originalName);
        UploadRules.checkPhoto(file, extension);
        Path vehicleDir = photosRoot.resolve(String.valueOf(vehicle.getId()));
        Path target = vehicleDir.resolve(label + extension);

        try {
            Files.createDirectories(vehicleDir);
            try (var in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.error("Failed to store vehicle photo for vehicle {} label {}", vehicle.getId(), label, e);
            throw new DriverException("Could not store photo.", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        VehiclePhoto photo = vehiclePhotoRepository
                .findByVehicleIdAndPhotoLabel(vehicle.getId(), label)
                .orElseGet(() -> VehiclePhoto.builder()
                        .vehicle(vehicle)
                        .photoLabel(label)
                        .build());
        String webPath = "/uploads/vehicle-photos/" + vehicle.getId() + "/" + label + extension;
        photo.setStoredPath(webPath);
        photo = vehiclePhotoRepository.save(photo);

        return new VehiclePhotoInfo(photo.getPhotoLabel(), photo.getStoredPath(), photo.getUploadedAt());
    }

    private Driver getVerifiedDriver(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new DriverException("Driver profile not found.", HttpStatus.NOT_FOUND));
        if (driver.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new DriverException("Complete verification first.", HttpStatus.FORBIDDEN);
        }
        return driver;
    }

    private VehicleResponse toResponse(Vehicle vehicle) {
        List<VehiclePhotoInfo> photos = vehiclePhotoRepository.findByVehicleId(vehicle.getId()).stream()
                .map(p -> new VehiclePhotoInfo(p.getPhotoLabel(), p.getStoredPath(), p.getUploadedAt()))
                .toList();
        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getMake(),
                vehicle.getModel(),
                vehicle.getYear(),
                vehicle.getPlateNumber(),
                vehicle.getColor(),
                vehicle.getSeatCapacity(),
                vehicle.getAvailableSeats(),
                vehicle.getVehicleType(),
                vehicle.isAcAvailable(),
                vehicle.isFemaleAttendant(),
                photos
        );
    }

    private static String extractExtension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        String ext = name.substring(dot).toLowerCase();
        if (!ext.substring(1).matches("[a-z0-9]{1,8}")) {
            return "";
        }
        return ext;
    }
}
