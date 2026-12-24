package com.novasys.school.driver.repository;

import com.novasys.school.driver.entity.VehiclePhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VehiclePhotoRepository extends JpaRepository<VehiclePhoto, Long> {

    List<VehiclePhoto> findByVehicleId(Long vehicleId);

    Optional<VehiclePhoto> findByVehicleIdAndPhotoLabel(Long vehicleId, String label);
}
