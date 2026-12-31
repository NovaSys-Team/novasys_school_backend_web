package com.novasys.school.tracking.repository;

import com.novasys.school.tracking.entity.RouteStop;
import com.novasys.school.tracking.entity.enums.StopType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;

@Repository
public interface RouteStopRepository extends JpaRepository<RouteStop, Long> {

    /** Stops in travel order, including inactive ones (for history). */
    List<RouteStop> findByRouteIdOrderByStopOrder(Long routeId);

    /** Active stops only, in travel order. Used when a trip is served. */
    List<RouteStop> findByRouteIdAndIsActiveTrueOrderByStopOrder(Long routeId);

    List<RouteStop> findByRouteIdAndIsActiveTrue(Long routeId);

    List<RouteStop> findByRouteIdAndStopType(Long routeId, StopType stopType);

    List<RouteStop> findByStudentId(Long studentId);

    List<RouteStop> findByRouteIdAndStudentIdAndIsActiveTrue(Long routeId, Long studentId);

    long countByRouteIdAndIsActiveTrue(Long routeId);

    void deleteByRouteId(Long routeId);

    /** Does this parent have a child, still on the service, with an active stop on the route? */
    @Query("""
           select count(s) > 0 from RouteStop s
           where s.route.id = :routeId
             and s.isActive = true
             and s.student.parent.id = :parentId
             and (s.student.active is null or s.student.active = true)
           """)
    boolean parentHasChildOnRoute(@Param("routeId") Long routeId, @Param("parentId") Long parentId);

    /** Every stop belonging to this parent's children who are still on the service. */
    @Query("""
           select s.id from RouteStop s
           where s.student.parent.id = :parentId
             and (s.student.active is null or s.student.active = true)
           """)
    Set<Long> findStopIdsByParentId(@Param("parentId") Long parentId);
}
