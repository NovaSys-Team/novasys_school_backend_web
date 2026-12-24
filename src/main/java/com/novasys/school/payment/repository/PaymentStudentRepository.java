package com.novasys.school.payment.repository;

import com.novasys.school.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Reads children for the Payment module only.
 *
 * <p>This exists so the Payment module does not have to modify the shared
 * {@code com.novasys.school.repository.StudentRepository}, which is owned by
 * another team member. It adds no new table and no new mapping — it is another
 * read-only view of the same {@code students} table.
 *
 * <p>If that shared repository later gains the same method, delete this one and
 * inject {@code StudentRepository} instead.
 */
@Repository
public interface PaymentStudentRepository extends JpaRepository<Student, Long> {

    /** Every child of one parent. */
    List<Student> findByParentId(Long parentId);
}
