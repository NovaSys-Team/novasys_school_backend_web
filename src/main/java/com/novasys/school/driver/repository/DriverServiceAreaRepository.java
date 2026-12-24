package com.novasys.school.driver.repository;

import com.novasys.school.driver.entity.DriverServiceArea;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface DriverServiceAreaRepository extends JpaRepository<DriverServiceArea, Long> {

    List<DriverServiceArea> findByDriverId(Long driverId);

    boolean existsByDriverIdAndAreaName(Long driverId, String areaName);

    @Transactional
    long deleteByDriverIdAndAreaName(Long driverId, String areaName);
}
