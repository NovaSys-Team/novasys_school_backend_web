package com.novasys.school.driver.repository;

import com.novasys.school.driver.entity.DriverPricing;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DriverPricingRepository extends JpaRepository<DriverPricing, Long> {

    Optional<DriverPricing> findByDriverId(Long driverId);
}
