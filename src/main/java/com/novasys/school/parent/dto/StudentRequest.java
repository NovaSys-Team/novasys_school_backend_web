package com.novasys.school.parent.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body of POST and PUT /api/parent/students.
 *
 * <p>Every maximum length matches the matching column in the {@code students} table, so a
 * value that is too long is refused here with a clear message instead of failing at the
 * database.
 *
 * <p>The parent is never part of this body: it always comes from the caller's token.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentRequest {

    static final int MIN_GRADE = 1;
    static final int MAX_GRADE = 13;
    static final String GRADE_OUT_OF_RANGE = "Grade must be between " + MIN_GRADE + " and " + MAX_GRADE;

    @NotBlank(message = "Full name is required")
    @Size(max = 160, message = "Full name must be at most 160 characters")
    private String fullName;

    @NotBlank(message = "School is required")
    @Size(max = 160, message = "School must be at most 160 characters")
    private String school;

    /**
     * The grade as a plain number, 1 to 13. It is stored as the bare digits ("5"), never as
     * a label like "Grade 5", so every module reads the same format.
     */
    @NotNull(message = "Grade is required")
    @Min(value = MIN_GRADE, message = GRADE_OUT_OF_RANGE)
    @Max(value = MAX_GRADE, message = GRADE_OUT_OF_RANGE)
    private Integer grade;

    @NotBlank(message = "Pickup address is required")
    @Size(max = 255, message = "Pickup address must be at most 255 characters")
    private String pickupAddress;

    @NotNull(message = "Pickup latitude is required")
    @DecimalMin(value = "-90.0", message = "Pickup latitude must be between -90 and 90")
    @DecimalMax(value = "90.0", message = "Pickup latitude must be between -90 and 90")
    private Double pickupLatitude;

    @NotNull(message = "Pickup longitude is required")
    @DecimalMin(value = "-180.0", message = "Pickup longitude must be between -180 and 180")
    @DecimalMax(value = "180.0", message = "Pickup longitude must be between -180 and 180")
    private Double pickupLongitude;

    @NotBlank(message = "Drop-off address is required")
    @Size(max = 255, message = "Drop-off address must be at most 255 characters")
    private String dropoffAddress;

    @NotNull(message = "Drop-off latitude is required")
    @DecimalMin(value = "-90.0", message = "Drop-off latitude must be between -90 and 90")
    @DecimalMax(value = "90.0", message = "Drop-off latitude must be between -90 and 90")
    private Double dropoffLatitude;

    @NotNull(message = "Drop-off longitude is required")
    @DecimalMin(value = "-180.0", message = "Drop-off longitude must be between -180 and 180")
    @DecimalMax(value = "180.0", message = "Drop-off longitude must be between -180 and 180")
    private Double dropoffLongitude;

    /** Allergies, medication, anything a driver should know. Optional. */
    @Size(max = 500, message = "Health note must be at most 500 characters")
    private String healthNote;
}
