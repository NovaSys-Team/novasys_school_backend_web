package com.novasys.school.entity;

import com.novasys.school.entity.enums.AttendanceStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Attendance record linking one student to one trip.
 *
 * <p><b>Stub entity.</b> Owned by the driver / trip module.
 */
@Entity
@Table(
    name = "trip_students",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_trip_student",
        columnNames = {"trip_id", "student_id"}
    )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TripStudent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Enumerated(EnumType.STRING)
    @Column(name = "attendance_status", nullable = false, length = 16)
    @Builder.Default
    private AttendanceStatus attendanceStatus = AttendanceStatus.EXPECTED;

    @Column(name = "boarded_at")
    private LocalDateTime boardedAt;

    @Column(name = "dropped_off_at")
    private LocalDateTime droppedOffAt;
}
