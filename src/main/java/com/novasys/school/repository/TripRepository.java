package com.novasys.school.repository;

import com.novasys.school.entity.Trip;
import com.novasys.school.entity.enums.TripStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TripRepository extends JpaRepository<Trip, Long> {

    List<Trip> findByDriverIdAndTripStatus(Long driverId, TripStatus tripStatus);
}
