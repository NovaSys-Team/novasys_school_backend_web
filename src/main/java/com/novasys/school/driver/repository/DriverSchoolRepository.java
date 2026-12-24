package com.novasys.school.driver.repository;

import com.novasys.school.driver.entity.DriverSchool;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DriverSchoolRepository extends JpaRepository<DriverSchool, Long> {

    List<DriverSchool> findByDriverId(Long driverId);

    boolean existsByDriverIdAndSchoolName(Long driverId, String schoolName);
}
