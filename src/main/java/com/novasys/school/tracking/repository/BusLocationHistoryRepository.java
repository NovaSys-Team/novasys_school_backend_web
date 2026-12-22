package com.novasys.school.tracking.repository;

import com.novasys.school.tracking.entity.BusLocationHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface BusLocationHistoryRepository extends JpaRepository<BusLocationHistory, Long> {

    List<BusLocationHistory> findByTripIdOrderByRecordedAtDesc(Long tripId);

    List<BusLocationHistory> findByTripIdOrderByRecordedAt(Long tripId);

    List<BusLocationHistory> findByTripIdOrderByRecordedAtDesc(Long tripId, Pageable pageable);

    List<BusLocationHistory> findByDriverIdAndRecordedAtBetween(
            Long driverId, LocalDateTime from, LocalDateTime to);
}
