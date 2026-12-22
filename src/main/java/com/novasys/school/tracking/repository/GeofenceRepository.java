package com.novasys.school.tracking.repository;

import com.novasys.school.tracking.entity.Geofence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GeofenceRepository extends JpaRepository<Geofence, Long> {

    Optional<Geofence> findByRouteStopId(Long routeStopId);

    /** All active geofences for the stops on a given route. */
    @Query("""
           select g from Geofence g
           where g.routeStop.route.id = :routeId
             and g.isActive = true
             and g.routeStop.isActive = true
           """)
    List<Geofence> findActiveByRouteId(@Param("routeId") Long routeId);

    List<Geofence> findByIsActiveTrue();
}
