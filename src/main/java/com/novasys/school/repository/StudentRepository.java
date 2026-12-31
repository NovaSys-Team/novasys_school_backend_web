package com.novasys.school.repository;

import com.novasys.school.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StudentRepository extends JpaRepository<Student, Long> {

    /**
     * Every child of one parent, removed ones included.
     *
     * <p>Same signature as the method in the payment module's own
     * {@code PaymentStudentRepository}, so that one can now be deleted and this repository
     * injected instead. Callers that only want children still on the service must filter
     * on {@link Student#isOnService()}.
     */
    List<Student> findByParentId(Long parentId);

    /**
     * One child, but only when it belongs to this parent.
     *
     * <p>This is the ownership check for the parent API: the parent id comes from the
     * caller's token, so another parent's id simply finds nothing and the caller is told
     * the child does not exist.
     */
    Optional<Student> findByIdAndParentId(Long id, Long parentId);
}
