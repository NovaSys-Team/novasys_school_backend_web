package com.novasys.school.driver.service;

import com.novasys.school.driver.dto.SubmitVerificationRequest;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Who may replace a verification document, and when a rejected driver may
 * resubmit.
 *
 * <p>Two bugs sit behind these. A verified driver could swap an approved
 * document and stay verified, and a rejected driver could resubmit without
 * uploading anything new: submitVerification flipped the rejected documents
 * back to PENDING by itself, so the admin received the same file they had
 * just turned down, with the reason wiped.
 */
class DriverDocumentRulesTests {

    private DriverRepository driverRepository;
    private DriverDocumentRepository documentRepository;
    private DriverVerificationService service;

    private static final Long USER_ID = 7L;
    private static final Long DRIVER_ID = 1L;

    @BeforeEach
    void setUp(@TempDir Path uploads) {
        driverRepository = mock(DriverRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        documentRepository = mock(DriverDocumentRepository.class);

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.of(User.builder().id(USER_ID).build()));
        when(documentRepository.findByDriverId(anyLong())).thenReturn(List.of());
        when(documentRepository.findByDriverIdAndDocumentType(anyLong(), any()))
                .thenReturn(Optional.empty());
        when(documentRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(driverRepository.save(any(Driver.class))).thenAnswer(call -> call.getArgument(0));

        service = new DriverVerificationService(
                driverRepository, documentRepository, userRepository, uploads.toString());
    }

    private static MultipartFile png() {
        return new MockMultipartFile("file", "licence.png", "image/png", new byte[512]);
    }

    /** A driver in the given state, already past submission. */
    private Driver driverIn(VerificationStatus status) {
        Driver driver = Driver.builder()
                .id(DRIVER_ID)
                .user(User.builder().id(USER_ID).build())
                .verificationStatus(status)
                .submittedAt(LocalDateTime.now().minusDays(1))
                .build();
        when(driverRepository.findByUserId(USER_ID)).thenReturn(Optional.of(driver));
        return driver;
    }

    private void existingDocument(DocumentType type, DocumentStatus status) {
        DriverDocument doc = DriverDocument.builder()
                .id(5L)
                .documentType(type)
                .documentStatus(status)
                .originalFileName("old.png")
                .storedPath("driver-documents/1/old.png")
                .build();
        when(documentRepository.findByDriverIdAndDocumentType(DRIVER_ID, type))
                .thenReturn(Optional.of(doc));
        when(documentRepository.findByDriverId(DRIVER_ID)).thenReturn(List.of(doc));
    }

    @Test
    void aDraftDriverCanStillUploadAnything() {
        Driver draft = Driver.builder()
                .id(DRIVER_ID)
                .user(User.builder().id(USER_ID).build())
                .verificationStatus(VerificationStatus.PENDING)
                .build();
        when(driverRepository.findByUserId(USER_ID)).thenReturn(Optional.of(draft));

        assertThat(service.uploadDocument(USER_ID, DocumentType.LICENCE, png())).isNotNull();
    }

    @Test
    void aDriverUnderReviewCannotSwapTheirDocuments() {
        driverIn(VerificationStatus.PENDING);

        assertThatThrownBy(() -> service.uploadDocument(USER_ID, DocumentType.LICENCE, png()))
                .isInstanceOf(DriverException.class)
                .hasMessageContaining("under review")
                .extracting(e -> ((DriverException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void aVerifiedDriverCannotSwapTheirDocuments() {
        driverIn(VerificationStatus.VERIFIED);

        assertThatThrownBy(() -> service.uploadDocument(USER_ID, DocumentType.LICENCE, png()))
                .isInstanceOf(DriverException.class)
                .hasMessageContaining("approved and cannot be changed");
    }

    @Test
    void aRejectedDriverMayReplaceARejectedDocument() {
        driverIn(VerificationStatus.REJECTED);
        existingDocument(DocumentType.LICENCE, DocumentStatus.REJECTED);

        assertThat(service.uploadDocument(USER_ID, DocumentType.LICENCE, png()).documentStatus())
                .as("a replaced file goes back into the queue")
                .isEqualTo(DocumentStatus.PENDING.name());
    }

    @Test
    void aRejectedDriverMayNotReplaceAnApprovedDocument() {
        driverIn(VerificationStatus.REJECTED);
        existingDocument(DocumentType.NIC, DocumentStatus.APPROVED);

        assertThatThrownBy(() -> service.uploadDocument(USER_ID, DocumentType.NIC, png()))
                .isInstanceOf(DriverException.class)
                .hasMessageContaining("already approved")
                .extracting(e -> ((DriverException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void resubmittingIsRefusedWhileADocumentIsStillRejected() {
        driverIn(VerificationStatus.REJECTED);
        existingDocument(DocumentType.LICENCE, DocumentStatus.REJECTED);

        assertThatThrownBy(() -> service.submitVerification(
                USER_ID, new SubmitVerificationRequest("SCHOOL_VAN", 12)))
                .isInstanceOf(DriverException.class)
                .hasMessageContaining("re-upload the rejected documents")
                .extracting(e -> ((DriverException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void resubmittingIsAllowedOnceTheRejectedDocumentHasBeenReplaced() {
        Driver driver = driverIn(VerificationStatus.REJECTED);
        existingDocument(DocumentType.LICENCE, DocumentStatus.REJECTED);

        service.uploadDocument(USER_ID, DocumentType.LICENCE, png());

        assertThat(service.submitVerification(
                USER_ID, new SubmitVerificationRequest("SCHOOL_VAN", 12)))
                .isNotNull();
        assertThat(driver.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
    }

    @Test
    void theAdminsRejectionNoteSurvivesAResubmission() {
        Driver driver = driverIn(VerificationStatus.REJECTED);
        driver.setReviewNote("Licence photo was blurred.");
        existingDocument(DocumentType.LICENCE, DocumentStatus.REJECTED);

        service.uploadDocument(USER_ID, DocumentType.LICENCE, png());
        service.submitVerification(USER_ID, new SubmitVerificationRequest("SCHOOL_VAN", 12));

        assertThat(driver.getReviewNote())
                .as("the reason for the last rejection is history, not something to wipe")
                .isEqualTo("Licence photo was blurred.");
    }

    @Test
    void aStoredDocumentIsNotNamedAfterItsType() {
        Driver draft = Driver.builder()
                .id(DRIVER_ID)
                .user(User.builder().id(USER_ID).build())
                .verificationStatus(VerificationStatus.PENDING)
                .build();
        when(driverRepository.findByUserId(USER_ID)).thenReturn(Optional.of(draft));

        service.uploadDocument(USER_ID, DocumentType.NIC, png());

        // The old name was NIC.png under the driver's id, which anyone could
        // guess once they knew the id.
        assertThat(savedDocument().getStoredPath())
                .startsWith("driver-documents/1/")
                .doesNotContain("NIC.png");
    }

    private DriverDocument savedDocument() {
        var captor = org.mockito.ArgumentCaptor.forClass(DriverDocument.class);
        org.mockito.Mockito.verify(documentRepository, org.mockito.Mockito.atLeastOnce())
                .save(captor.capture());
        return captor.getValue();
    }
}
