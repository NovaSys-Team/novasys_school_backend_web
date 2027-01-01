package com.novasys.school.parent.dto;

import com.novasys.school.entity.Student;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** One child, as the parent app sees it. It never carries the parent's own account details. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentResponse {

    private Long id;
    private String fullName;
    private String school;

    /**
     * The grade as a plain number, matching what {@link StudentRequest} accepts.
     *
     * <p>Null if the stored text is not a plain 1 to 13 number. This API only ever writes
     * bare digits, so that can happen only for a row written by hand or by another module.
     * Returning null is deliberate: it keeps a tidy old row from breaking the whole list.
     */
    private Integer grade;

    private String pickupAddress;
    private Double pickupLatitude;
    private Double pickupLongitude;
    private String dropoffAddress;
    private Double dropoffLatitude;
    private Double dropoffLongitude;
    private String healthNote;

    /** True while the child is on the service. A removed child is false. */
    private boolean active;

    private LocalDateTime createdAt;

    public static StudentResponse from(Student student) {
        return StudentResponse.builder()
                .id(student.getId())
                .fullName(student.getFullName())
                .school(student.getSchool())
                .grade(gradeNumber(student.getGrade()))
                .pickupAddress(student.getPickupAddress())
                .pickupLatitude(student.getPickupLatitude())
                .pickupLongitude(student.getPickupLongitude())
                .dropoffAddress(student.getDropoffAddress())
                .dropoffLatitude(student.getDropoffLatitude())
                .dropoffLongitude(student.getDropoffLongitude())
                .healthNote(student.getHealthNote())
                .active(student.isOnService())
                .createdAt(student.getCreatedAt())
                .build();
    }

    /** Reads the stored grade text back as a number, or null when it is not one. */
    private static Integer gradeNumber(String grade) {
        if (grade == null) {
            return null;
        }
        try {
            int number = Integer.parseInt(grade.trim());
            return number >= StudentRequest.MIN_GRADE && number <= StudentRequest.MAX_GRADE ? number : null;
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }
}
