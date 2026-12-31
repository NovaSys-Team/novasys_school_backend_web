package com.novasys.school.tracking.repository;

import com.novasys.school.tracking.entity.DriverHomePoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DriverHomePointRepository extends JpaRepository<DriverHomePoint, Long> {

    Optional<DriverHomePoint> findByDriverId(Long driverId);
}
