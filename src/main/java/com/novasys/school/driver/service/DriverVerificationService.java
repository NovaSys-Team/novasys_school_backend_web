package com.novasys.school.driver.service;

import com.novasys.school.driver.dto.AdminReviewRequest;
import com.novasys.school.driver.dto.SubmitVerificationRequest;
import com.novasys.school.driver.dto.VerificationStatusResponse;
import com.novasys.school.driver.dto.VerificationStatusResponse.DocumentInfo;
import com.novasys.school.driver.entity.DocumentStatus;
import com.novasys.school.driver.entity.DocumentType;
import com.novasys.school.driver.entity.DriverDocument;
import com.novasys.school.driver.exception.DriverException;
import com.novasys.school.driver.repository.DriverDocumentRepository;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class DriverVerificationService {

    private static final Logger log = LoggerFactory.getLogger(DriverVerificationService.class);

    private static final Set<String> ALLOWED_VEHICLE_TYPES = Set.of("SCHOOL_VAN", "MINI_BUS", "BUS");

    private final DriverRepository driverRepository;
    private final DriverDocumentRepository driverDocumentRepository;
    private final UserRepository userRepository;
    private final Path uploadsRoot;

    public DriverVerificationService(DriverRepository driverRepository,
                                     DriverDocumentRepository driverDocumentRepository,
                                     UserRepository userRepository,
                                     @Value("${novasys.uploads.driver-documents:uploads/driver-documents}") String uploadsRoot) {
        this.driverRepository = driverRepository;
        this.driverDocumentRepository = driverDocumentRepository;
        this.userRepository = userRepository;
        this.uploadsRoot = Paths.get(uploadsRoot).toAbsolutePath();
    }

    @Transactional
    public VerificationStatusResponse submitVerification(Long userId, SubmitVerificationRequest request) {
        String vehicleType = request.vehicleType();
        if (!ALLOWED_VEHICLE_TYPES.contains(vehicleType)) {
            throw new DriverException("Vehicle type must be SCHOOL_VAN, MINI_BUS or BUS.", HttpStatus.BAD_REQUEST);
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new DriverException("User not found.", HttpStatus.NOT_FOUND));

        Optional<Driver> existing = driverRepository.findByUserId(userId);
        Driver driver;
        if (existing.isPresent()) {
            driver = existing.get();
            VerificationStatus status = driver.getVerificationStatus();
            // A draft is also stored as PENDING, so submittedAt is what says
            // whether this driver has really submitted already.
            if (status == VerificationStatus.PENDING && driver.getSubmittedAt() != null) {
                throw new DriverException("Verification already submitted.", HttpStatus.CONFLICT);
            }
            if (status == VerificationStatus.VERIFIED) {
                throw new DriverException("Already verified.", HttpStatus.CONFLICT);
            }
            if (status == VerificationStatus.SUSPENDED) {
                throw new DriverException("Account is suspended.", HttpStatus.CONFLICT);
            }
            // REJECTED: allow resubmission. Reset rejected docs to PENDING and clear review fields.
            List<DriverDocument> docs = driverDocumentRepository.findByDriverId(driver.getId());
            for (DriverDocument doc : docs) {
                if (doc.getDocumentStatus() == DocumentStatus.REJECTED) {
                    doc.setDocumentStatus(DocumentStatus.PENDING);
                    doc.setRejectionNote(null);
                }
            }
            driver.setSubmittedVehicleType(vehicleType);
            driver.setSubmittedSeatCapacity(request.seatCapacity());
            driver.setVerificationStatus(VerificationStatus.PENDING);
            driver.setReviewNote(null);
            driver.setReviewedBy(null);
            driver.setReviewedAt(null);
            driver.setSubmittedAt(LocalDateTime.now());
        } else {
            driver = Driver.builder()
                    .user(user)
                    .licenseNumber(null)
                    .verificationStatus(VerificationStatus.PENDING)
                    .submittedVehicleType(vehicleType)
                    .submittedSeatCapacity(request.seatCapacity())
                    .submittedAt(LocalDateTime.now())
                    .build();
            driver = driverRepository.save(driver);
        }

        return toStatusResponse(driver);
    }

    @Transactional
    public DocumentInfo uploadDocument(Long userId, DocumentType type, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new DriverException("File is required.", HttpStatus.BAD_REQUEST);
        }

        // D01 asks for the documents before the driver submits, so the first
        // upload starts the record. It stays a draft until submitVerification
        // stamps submittedAt.
        Driver driver = driverRepository.findByUserId(userId).orElseGet(() -> startDraft(userId));

        String originalName = Optional.ofNullable(file.getOriginalFilename()).orElse("upload");
        String extension = extractExtension(originalName);
        UploadRules.checkDocument(file, extension);
        Path driverDir = uploadsRoot.resolve(String.valueOf(driver.getId()));
        Path target = driverDir.resolve(type.name() + extension);

        try {
            Files.createDirectories(driverDir);
            try (var in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.error("Failed to store document for driver {} type {}", driver.getId(), type, e);
            throw new DriverException("Could not store file.", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        DriverDocument doc = driverDocumentRepository
                .findByDriverIdAndDocumentType(driver.getId(), type)
                .orElseGet(() -> DriverDocument.builder()
                        .driver(driver)
                        .documentType(type)
                        .documentStatus(DocumentStatus.PENDING)
                        .build());

        // Replacing a previously rejected file resets it to PENDING for admin re-review.
        doc.setDocumentStatus(DocumentStatus.PENDING);
        doc.setRejectionNote(null);
        doc.setOriginalFileName(originalName);
        doc.setStoredPath("/uploads/driver-documents/" + driver.getId() + "/" + type.name() + extension);
        doc.setFileSize(file.getSize());
        doc.setContentType(file.getContentType());
        doc = driverDocumentRepository.save(doc);

        return toDocumentInfo(doc);
    }

    @Transactional(readOnly = true)
    public VerificationStatusResponse getVerificationStatus(Long userId) {
        Optional<Driver> existing = driverRepository.findByUserId(userId);
        if (existing.isEmpty()) {
            // Nothing started yet: the same draft state the app shows once the
            // record exists but has not been submitted.
            return new VerificationStatusResponse(
                    null, "DRAFT", null, null, List.of(), null, null, null, null);
        }
        return toStatusResponse(existing.get());
    }

    @Transactional
    public VerificationStatusResponse adminReview(Long driverId, AdminReviewRequest request) {
        Driver driver = driverRepository.findById(driverId)
                .orElseThrow(() -> new DriverException("Driver not found.", HttpStatus.NOT_FOUND));

        String decision = request.decision();
        if (decision == null
                || !(decision.equals("VERIFIED") || decision.equals("REJECTED"))) {
            throw new DriverException("Decision must be VERIFIED or REJECTED.", HttpStatus.BAD_REQUEST);
        }

        List<DriverDocument> docs = driverDocumentRepository.findByDriverId(driver.getId());

        if (decision.equals("VERIFIED")) {
            for (DriverDocument doc : docs) {
                doc.setDocumentStatus(DocumentStatus.APPROVED);
                doc.setRejectionNote(null);
            }
            driver.setVerificationStatus(VerificationStatus.VERIFIED);
            driver.setReviewNote(request.note());
        } else {
            if (request.note() == null || request.note().isBlank()) {
                throw new DriverException("Rejection note is required.", HttpStatus.BAD_REQUEST);
            }
            if (request.documents() == null || request.documents().isEmpty()) {
                throw new DriverException("Per-document decisions are required for rejection.",
                        HttpStatus.BAD_REQUEST);
            }
            for (AdminReviewRequest.DocumentDecision dd : request.documents()) {
                DocumentType type;
                try {
                    type = DocumentType.valueOf(dd.documentType());
                } catch (IllegalArgumentException ex) {
                    throw new DriverException("Unknown document type: " + dd.documentType(),
                            HttpStatus.BAD_REQUEST);
                }
                DocumentStatus newStatus;
                try {
                    newStatus = DocumentStatus.valueOf(dd.status());
                } catch (IllegalArgumentException ex) {
                    throw new DriverException("Document status must be APPROVED or REJECTED.",
                            HttpStatus.BAD_REQUEST);
                }
                if (newStatus != DocumentStatus.APPROVED && newStatus != DocumentStatus.REJECTED) {
                    throw new DriverException("Document status must be APPROVED or REJECTED.",
                            HttpStatus.BAD_REQUEST);
                }
                DriverDocument doc = driverDocumentRepository
                        .findByDriverIdAndDocumentType(driver.getId(), type)
                        .orElseThrow(() -> new DriverException(
                                "Document not found for this driver: " + type,
                                HttpStatus.NOT_FOUND));
                doc.setDocumentStatus(newStatus);
                doc.setRejectionNote(newStatus == DocumentStatus.REJECTED ? dd.note() : null);
            }
            driver.setVerificationStatus(VerificationStatus.REJECTED);
            driver.setReviewNote(request.note());
        }

        driver.setReviewedBy(request.reviewerName());
        driver.setReviewedAt(LocalDateTime.now());

        return toStatusResponse(driver);
    }

    /**
     * Starts a driver record so documents can be stored before the driver
     * submits. submittedAt stays null, which is what marks it a draft.
     */
    private Driver startDraft(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new DriverException("User not found.", HttpStatus.NOT_FOUND));
        return driverRepository.save(Driver.builder()
                .user(user)
                .verificationStatus(VerificationStatus.PENDING)
                .build());
    }

    /**
     * The stored status is PENDING from the moment the record exists, but the
     * app must not show "under review" until the driver has actually
     * submitted. submittedAt separates the two. DRAFT is reported, never
     * stored: adding it to the enum would break the drivers table's existing
     * check constraint, which ddl-auto=update does not alter.
     */
    private static String statusFor(Driver driver) {
        if (driver.getSubmittedAt() == null) {
            return "DRAFT";
        }
        return driver.getVerificationStatus() != null ? driver.getVerificationStatus().name() : null;
    }

    private VerificationStatusResponse toStatusResponse(Driver driver) {
        List<DriverDocument> docs = driverDocumentRepository.findByDriverId(driver.getId());
        List<DocumentInfo> infos = docs.stream().map(this::toDocumentInfo).toList();
        return new VerificationStatusResponse(
                driver.getId(),
                statusFor(driver),
                driver.getSubmittedVehicleType(),
                driver.getSubmittedSeatCapacity(),
                infos,
                driver.getReviewNote(),
                driver.getReviewedBy(),
                driver.getSubmittedAt(),
                driver.getReviewedAt()
        );
    }

    private DocumentInfo toDocumentInfo(DriverDocument doc) {
        return new DocumentInfo(
                doc.getDocumentType().name(),
                doc.getDocumentStatus().name(),
                doc.getRejectionNote(),
                doc.getOriginalFileName(),
                doc.getUploadedAt()
        );
    }

    private static String extractExtension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        String ext = name.substring(dot).toLowerCase();
        // Keep extension short and safe: letters/digits only.
        if (!ext.substring(1).matches("[a-z0-9]{1,8}")) {
            return "";
        }
        return ext;
    }
}
