package com.novasys.school.tracking.repository;

import com.novasys.school.tracking.entity.TripRouteModification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface TripRouteModificationRepository extends JpaRepository<TripRouteModification, Long> {

    List<TripRouteModification> findByTripId(Long tripId);

    List<TripRouteModification> findByTripIdAndModificationType(Long tripId, String modificationType);

    List<TripRouteModification> findByTripIdAndStudentId(Long tripId, Long studentId);

    Optional<TripRouteModification> findTopByTripIdAndStudentIdOrderByIdDesc(Long tripId, Long studentId);

    /** Students whose newest modification on this trip is EXCLUDED. */
    @Query("""
           select m.student.id from TripRouteModification m
           where m.trip.id = :tripId
             and m.modificationType = 'EXCLUDED'
             and m.id = (select max(m2.id) from TripRouteModification m2
                         where m2.trip.id = :tripId and m2.student.id = m.student.id)
           """)
    Set<Long> findExcludedStudentIds(@Param("tripId") Long tripId);
}
