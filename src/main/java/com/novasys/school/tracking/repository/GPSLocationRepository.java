package com.novasys.school.tracking.repository;

import com.novasys.school.tracking.entity.GPSLocation;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface GPSLocationRepository extends JpaRepository<GPSLocation, Long> {

    /** Newest-first fixes for a trip. Supports pagination for history views. */
    List<GPSLocation> findByTripIdOrderByTimestampDesc(Long tripId);

    List<GPSLocation> findByTripIdOrderByTimestampDesc(Long tripId, Pageable pageable);

    /** Latest valid fix (for the "live" dot on the map). */
    Optional<GPSLocation> findFirstByTripIdAndIsValidTrueOrderByTimestampDesc(Long tripId);

    /** Latest fix ignoring validity (for debugging stale/invalid samples). */
    Optional<GPSLocation> findTopByTripIdOrderByTimestampDesc(Long tripId);

    List<GPSLocation> findByTripIdAndTimestampBetweenOrderByTimestampAsc(
            Long tripId, LocalDateTime from, LocalDateTime to);

    long countByTripIdAndIsValidTrue(Long tripId);
}
