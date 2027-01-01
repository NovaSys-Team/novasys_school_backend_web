package com.novasys.school.tracking.repository;

import com.novasys.school.entity.Trip;
import com.novasys.school.tracking.dto.ChildTripResponse;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Read-only: finds trips through the children on them. */
public interface ChildTripRepository extends Repository<Trip, Long> {

    /**
     * Running trips with a stop for one of this parent's children, newest first. Follows the same
     * rule as {@link RouteStopRepository#parentHasChildOnRoute}, so every trip listed can be opened.
     */
    @Query("""
           select new com.novasys.school.tracking.dto.ChildTripResponse(
               t.id, t.tripType, attendance.attendanceStatus,
               child.id, child.fullName,
               stop.latitude, stop.longitude, stop.address,
               r.school, r.schoolLatitude, r.schoolLongitude,
               driverUser.fullName, driverUser.phone,
               v.plateNumber, v.make, v.model)
           from Trip t
             join t.route r
             join t.driver d
             join d.user driverUser
             join t.vehicle v
             join RouteStop stop on stop.route = r
             join stop.student child
             left join TripStudent attendance on attendance.trip = t and attendance.student = child
           where t.tripStatus = com.novasys.school.entity.enums.TripStatus.ACTIVE
             and child.parent.id = :parentId
             and (child.active is null or child.active = true)
             and stop.isActive = true
             and ((t.tripType = com.novasys.school.entity.enums.TripType.MORNING
                     and stop.stopType = com.novasys.school.tracking.entity.enums.StopType.PICKUP)
               or (t.tripType = com.novasys.school.entity.enums.TripType.AFTERNOON
                     and stop.stopType = com.novasys.school.tracking.entity.enums.StopType.DROPOFF))
           order by t.tripDate desc, t.id desc, child.fullName
           """)
    List<ChildTripResponse> findRunningTripsOfParent(@Param("parentId") Long parentId);
}
