package com.novasys.school.tracking.repository;

import com.novasys.school.tracking.entity.GeofenceEvent;
import com.novasys.school.tracking.entity.enums.EventType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GeofenceEventRepository extends JpaRepository<GeofenceEvent, Long> {

    List<GeofenceEvent> findByTripId(Long tripId);

    List<GeofenceEvent> findByTripIdOrderByTimestampDesc(Long tripId);

    List<GeofenceEvent> findByGeofenceId(Long geofenceId);

    List<GeofenceEvent> findByGeofenceIdAndTripId(Long geofenceId, Long tripId);

    /** Most recent event for a (geofence, trip) pair — used to debounce ARRIVAL/DEPARTURE pairs. */
    Optional<GeofenceEvent> findTopByGeofenceIdAndTripIdOrderByTimestampDesc(
            Long geofenceId, Long tripId);

    List<GeofenceEvent> findByTripIdAndEventType(Long tripId, EventType eventType);
}
