package com.novasys.school.tracking.repository;

import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.StopType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RouteStopRepository extends JpaRepository<RouteStop, Long> {

    /** Stops in travel order, including inactive ones (for history). */
    List<RouteStop> findByRouteIdOrderByStopOrder(Long routeId);

    /** Active stops only, in travel order. Used when a trip is served. */
    List<RouteStop> findByRouteIdAndIsActiveTrueOrderByStopOrder(Long routeId);

    List<RouteStop> findByRouteIdAndIsActiveTrue(Long routeId);

    List<RouteStop> findByRouteIdAndStopType(Long routeId, StopType stopType);

    List<RouteStop> findByStudentId(Long studentId);

    Optional<RouteStop> findByRouteIdAndStudentIdAndIsActiveTrue(Long routeId, Long studentId);

    long countByRouteIdAndIsActiveTrue(Long routeId);

    void deleteByRouteId(Long routeId);
}
