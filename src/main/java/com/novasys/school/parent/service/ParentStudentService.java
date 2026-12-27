package com.novasys.school.parent.service;

import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.parent.dto.StudentRequest;
import com.novasys.school.parent.dto.StudentResponse;
import com.novasys.school.parent.exception.ParentException;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/**
 * A parent's own children.
 *
 * <p>Every method takes the parent id that came out of the verified token, so a parent can
 * only ever reach their own children. A child that belongs to someone else is reported as
 * not found, never as forbidden: a 403 would confirm that the id exists.
 */
@Service
public class ParentStudentService {

    static final String CHILD_NOT_FOUND = "That child was not found.";

    private final StudentRepository studentRepository;
    private final UserRepository userRepository;

    public ParentStudentService(StudentRepository studentRepository, UserRepository userRepository) {
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
    }

    /** The parent's children that are still on the service, oldest first. */
    @Transactional(readOnly = true)
    public List<StudentResponse> list(Long parentId) {
        return studentRepository.findByParentId(parentId).stream()
                .filter(Student::isOnService)
                .sorted(Comparator.comparing(Student::getId))
                .map(StudentResponse::from)
                .toList();
    }

    /** One child of this parent. A removed child counts as not found. */
    @Transactional(readOnly = true)
    public StudentResponse get(Long parentId, Long studentId) {
        return StudentResponse.from(load(parentId, studentId));
    }

    /** Adds a child to this parent. */
    @Transactional
    public StudentResponse create(Long parentId, StudentRequest request) {
        User parent = loadParent(parentId);
        Student student = Student.builder()
                .parent(parent)
                .active(true)
                .build();
        apply(request, student);
        return StudentResponse.from(studentRepository.save(student));
    }

    /** Replaces the details of one child of this parent. */
    @Transactional
    public StudentResponse update(Long parentId, Long studentId, StudentRequest request) {
        Student student = load(parentId, studentId);
        apply(request, student);
        return StudentResponse.from(studentRepository.save(student));
    }

    /**
     * Removes a child from the parent's list.
     *
     * <p><b>This is a soft delete on purpose.</b> Three other modules hold a NOT NULL
     * foreign key to {@code students}: the tracking module's {@code route_stops} and
     * {@code trip_route_modifications}, and the payment module's
     * {@code payment_invoice_lines}. Deleting the row would either fail on those
     * constraints or destroy a past invoice line, so the row stays and only
     * {@code active} is set to false. The child then disappears from the parent's list
     * while every route and invoice that refers to it still reads.
     */
    @Transactional
    public void remove(Long parentId, Long studentId) {
        Student student = load(parentId, studentId);
        student.setActive(false);
        studentRepository.save(student);
    }

    /** Copies the request onto the child. Grade is stored as bare digits, never "Grade 5". */
    private void apply(StudentRequest request, Student student) {
        student.setFullName(request.getFullName().trim());
        student.setSchool(request.getSchool().trim());
        student.setGrade(String.valueOf(request.getGrade()));
        student.setPickupAddress(request.getPickupAddress().trim());
        student.setPickupLatitude(request.getPickupLatitude());
        student.setPickupLongitude(request.getPickupLongitude());
        student.setDropoffAddress(request.getDropoffAddress().trim());
        student.setDropoffLatitude(request.getDropoffLatitude());
        student.setDropoffLongitude(request.getDropoffLongitude());
        student.setHealthNote(blankToNull(request.getHealthNote()));
    }

    /** One child of this parent that is still on the service, or 404. */
    private Student load(Long parentId, Long studentId) {
        return studentRepository.findByIdAndParentId(studentId, parentId)
                .filter(Student::isOnService)
                .orElseThrow(() -> new ParentException(CHILD_NOT_FOUND, HttpStatus.NOT_FOUND));
    }

    /**
     * The parent account itself, needed to own a new child. The token proves the role, but
     * the account can have been deleted since the token was issued, so it is checked again.
     */
    private User loadParent(Long parentId) {
        return userRepository.findById(parentId)
                .filter(user -> user.getRole() == Role.PARENT)
                .orElseThrow(() -> new ParentException(ParentService.ACCOUNT_NOT_FOUND, HttpStatus.UNAUTHORIZED));
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
