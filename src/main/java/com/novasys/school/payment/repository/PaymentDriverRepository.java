package com.novasys.school.payment.repository;

import com.novasys.school.entity.Driver;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Reads driver profiles for the Payment module only.
 *
 * <p>This exists so the Payment module does not have to modify the shared
 * {@code com.novasys.school.repository.DriverRepository}, which is owned by
 * another team member. It adds no new table and no new mapping — it is another
 * read-only view of the same {@code drivers} table.
 *
 * <p>It is needed because a JWT carries the caller's USER id, not their DRIVER
 * id, so every driver endpoint has to map one to the other.
 *
 * <p>If that shared repository later gains the same method, delete this one and
 * inject {@code DriverRepository} instead.
 */
@Repository
public interface PaymentDriverRepository extends JpaRepository<Driver, Long> {

    /** The driver profile belonging to one user account. */
    Optional<Driver> findByUserId(Long userId);
}
