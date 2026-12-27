package com.novasys.school.driver.service;

import com.novasys.school.driver.dto.DriverProfileRequest;
import com.novasys.school.driver.dto.DriverProfileResponse;
import com.novasys.school.driver.exception.DriverException;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.UserRepository;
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
import java.util.Optional;

@Service
public class DriverProfileService {

    private static final Logger log = LoggerFactory.getLogger(DriverProfileService.class);

    private final DriverRepository driverRepository;
    private final UserRepository userRepository;
    private final Path photosRoot;

    public DriverProfileService(DriverRepository driverRepository,
                                UserRepository userRepository,
                                @Value("${novasys.uploads.driver-photos:uploads/driver-photos}") String photosRoot) {
        this.driverRepository = driverRepository;
        this.userRepository = userRepository;
        this.photosRoot = Paths.get(photosRoot).toAbsolutePath();
    }

    @Transactional(readOnly = true)
    public DriverProfileResponse getProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new DriverException("User not found.", HttpStatus.NOT_FOUND));

        Optional<Driver> existing = driverRepository.findByUserId(userId);
        String[] names = splitFullName(user.getFullName());

        if (existing.isEmpty()) {
            return new DriverProfileResponse(
                    null,
                    names[0],
                    names[1],
                    user.getPhone(),
                    user.getEmail(),
                    null, null, null, null, null, null, null, null,
                    false, false, null);
        }

        Driver driver = existing.get();
        return new DriverProfileResponse(
                driver.getId(),
                names[0],
                names[1],
                user.getPhone(),
                user.getEmail(),
                driver.getNic(),
                driver.getLicenseNumber(),
                driver.getAddress(),
                driver.getBankName(),
                driver.getBankBranch(),
                driver.getAccountNumber(),
                driver.getAccountHolder(),
                driver.getPhotoUrl(),
                driver.isProfileCompleted(),
                driver.isSetupCompleted(),
                driver.getVerificationStatus() != null ? driver.getVerificationStatus().name() : null
        );
    }

    @Transactional
    public DriverProfileResponse updateProfile(Long userId, DriverProfileRequest request) {
        Driver driver = getVerifiedDriver(userId);
        User user = driver.getUser();

        String first = request.firstName() == null ? "" : request.firstName().trim();
        String last = request.lastName() == null ? "" : request.lastName().trim();
        String fullName = last.isEmpty() ? first : first + " " + last;
        user.setFullName(fullName);
        user.setPhone(request.phone());

        driver.setNic(request.nic());
        driver.setLicenseNumber(request.licenseNo());
        driver.setAddress(request.address());
        driver.setBankName(request.bankName());
        driver.setBankBranch(request.bankBranch());
        driver.setAccountNumber(request.accountNumber());
        driver.setAccountHolder(request.accountHolder());
        driver.setProfileCompleted(true);

        return getProfile(userId);
    }

    @Transactional
    public String uploadPhoto(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new DriverException("File is required.", HttpStatus.BAD_REQUEST);
        }
        Driver driver = getVerifiedDriver(userId);

        String originalName = Optional.ofNullable(file.getOriginalFilename()).orElse("profile");
        String extension = extractExtension(originalName);
        UploadRules.checkPhoto(file, extension);
        Path driverDir = photosRoot.resolve(String.valueOf(driver.getId()));
        Path target = driverDir.resolve("profile" + extension);

        try {
            Files.createDirectories(driverDir);
            try (var in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.error("Failed to store photo for driver {}", driver.getId(), e);
            throw new DriverException("Could not store photo.", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        String webPath = "/uploads/driver-photos/" + driver.getId() + "/profile" + extension;
        driver.setPhotoUrl(webPath);
        return webPath;
    }

    private Driver getVerifiedDriver(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new DriverException("Driver profile not found.", HttpStatus.NOT_FOUND));
        if (driver.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new DriverException("Complete verification first.", HttpStatus.FORBIDDEN);
        }
        return driver;
    }

    private static String[] splitFullName(String fullName) {
        if (fullName == null) {
            return new String[]{"", ""};
        }
        String trimmed = fullName.trim();
        if (trimmed.isEmpty()) {
            return new String[]{"", ""};
        }
        int space = trimmed.indexOf(' ');
        if (space < 0) {
            return new String[]{trimmed, ""};
        }
        String first = trimmed.substring(0, space).trim();
        String rest = trimmed.substring(space + 1).trim();
        return new String[]{first, rest};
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
