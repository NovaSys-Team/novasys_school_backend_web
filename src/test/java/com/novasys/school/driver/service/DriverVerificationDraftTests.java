package com.novasys.school.driver.service;

import com.novasys.school.driver.dto.SubmitVerificationRequest;
import com.novasys.school.driver.dto.VerificationStatusResponse;
import com.novasys.school.driver.entity.DocumentType;
import com.novasys.school.driver.repository.DriverDocumentRepository;
import com.novasys.school.entity.Driver;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.VerificationStatus;
import com.novasys.school.repository.DriverRepository;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * D01 asks a driver for their documents before they submit, but uploading used
 * to need a driver row that only submitting created. A new driver could
 * therefore never upload anything. These cover the way out of that deadlock.
 */
class DriverVerificationDraftTests {

    private DriverRepository driverRepository;
    private UserRepository userRepository;
    private DriverDocumentRepository documentRepository;
    private DriverVerificationService service;

    private static final Long USER_ID = 7L;

    @BeforeEach
    void setUp(@org.junit.jupiter.api.io.TempDir Path uploads) {
        driverRepository = mock(DriverRepository.class);
        userRepository = mock(UserRepository.class);
        documentRepository = mock(DriverDocumentRepository.class);

        User user = User.builder().id(USER_ID).build();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(documentRepository.findByDriverId(anyLong())).thenReturn(List.of());
        when(documentRepository.findByDriverIdAndDocumentType(anyLong(), any()))
                .thenReturn(Optional.empty());
        when(documentRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(driverRepository.save(any(Driver.class))).thenAnswer(call -> {
            Driver d = call.getArgument(0);
            if (d.getId() == null) {
                d.setId(1L);
            }
            return d;
        });

        service = new DriverVerificationService(
                driverRepository, documentRepository, userRepository, uploads.toString());
    }

    private static MultipartFile png() {
        return new MockMultipartFile("file", "licence.png", "image/png", new byte[512]);
    }

    private static SubmitVerificationRequest submission() {
        return new SubmitVerificationRequest("SCHOOL_VAN", 12);
    }

    @Test
    void aNewDriverCanUploadBeforeSubmitting() {
        when(driverRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        // Before the fix this threw "Submit verification first."
        assertThat(service.uploadDocument(USER_ID, DocumentType.LICENCE, png())).isNotNull();
    }

    @Test
    void theFirstUploadLeavesTheDriverInDraftNotUnderReview() {
        when(driverRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        service.uploadDocument(USER_ID, DocumentType.LICENCE, png());

        Driver created = createdDriver();
        assertThat(created.getSubmittedAt())
                .as("submittedAt is what marks a draft")
                .isNull();
        assertThat(statusReportedFor(created)).isEqualTo("DRAFT");
    }

    @Test
    void aDriverWhoHasNotStartedIsReportedAsDraft() {
        when(driverRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        assertThat(service.getVerificationStatus(USER_ID).verificationStatus()).isEqualTo("DRAFT");
    }

    @Test
    void submittingADraftIsAllowedAndMovesItToUnderReview() {
        Driver draft = draft();
        when(driverRepository.findByUserId(USER_ID)).thenReturn(Optional.of(draft));

        VerificationStatusResponse after = service.submitVerification(USER_ID, submission());

        assertThat(after.verificationStatus()).isEqualTo("PENDING");
        assertThat(draft.getSubmittedAt()).isNotNull();
        assertThat(draft.getSubmittedVehicleType()).isEqualTo("SCHOOL_VAN");
    }

    @Test
    void submittingTwiceIsStillRefused() {
        Driver submitted = draft();
        submitted.setSubmittedAt(LocalDateTime.now());
        when(driverRepository.findByUserId(USER_ID)).thenReturn(Optional.of(submitted));

        assertThat(org.junit.jupiter.api.Assertions.assertThrows(
                com.novasys.school.driver.exception.DriverException.class,
                () -> service.submitVerification(USER_ID, submission())))
                .hasMessageContaining("already submitted");
    }

    @Test
    void anAlreadySubmittedDriverIsReportedAsPendingNotDraft() {
        Driver submitted = draft();
        submitted.setSubmittedAt(LocalDateTime.now());
        when(driverRepository.findByUserId(USER_ID)).thenReturn(Optional.of(submitted));

        assertThat(service.getVerificationStatus(USER_ID).verificationStatus()).isEqualTo("PENDING");
    }

    private Driver draft() {
        return Driver.builder()
                .id(1L)
                .user(User.builder().id(USER_ID).build())
                .verificationStatus(VerificationStatus.PENDING)
                .build();
    }

    private Driver createdDriver() {
        org.mockito.ArgumentCaptor<Driver> captor = org.mockito.ArgumentCaptor.forClass(Driver.class);
        org.mockito.Mockito.verify(driverRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    private String statusReportedFor(Driver driver) {
        when(driverRepository.findByUserId(USER_ID)).thenReturn(Optional.of(driver));
        return service.getVerificationStatus(USER_ID).verificationStatus();
    }
}
