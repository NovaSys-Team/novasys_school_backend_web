package com.novasys.school.payment.repository;

import com.novasys.school.payment.entity.DriverPricing;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DriverPricingRepository extends JpaRepository<DriverPricing, Long> {

    /** The price a driver is charging right now. */
    Optional<DriverPricing> findByDriverIdAndIsActiveTrue(Long driverId);
}
