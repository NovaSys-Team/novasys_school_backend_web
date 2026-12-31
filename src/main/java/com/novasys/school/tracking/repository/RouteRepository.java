package com.novasys.school.tracking.repository;

import com.novasys.school.tracking.entity.Route;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RouteRepository extends JpaRepository<Route, Long> {

    List<Route> findByDriverId(Long driverId);

    Optional<Route> findByDriverIdAndIsActiveTrue(Long driverId);

    List<Route> findByIsActiveTrue();

    Optional<Route> findByIdAndIsActiveTrue(Long id);

    List<Route> findByVehicleId(Long vehicleId);
}
