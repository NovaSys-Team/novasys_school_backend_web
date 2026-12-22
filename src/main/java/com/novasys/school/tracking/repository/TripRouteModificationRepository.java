package com.novasys.school.tracking.repository;

import com.novasys.school.tracking.entity.TripRouteModification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TripRouteModificationRepository extends JpaRepository<TripRouteModification, Long> {

    List<TripRouteModification> findByTripId(Long tripId);

    List<TripRouteModification> findByTripIdAndModificationType(Long tripId, String modificationType);

    List<TripRouteModification> findByTripIdAndStudentId(Long tripId, Long studentId);

    boolean existsByTripIdAndStudentIdAndModificationType(Long tripId, Long studentId, String modificationType);
}
