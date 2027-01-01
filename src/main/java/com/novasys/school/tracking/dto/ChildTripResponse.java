package com.novasys.school.tracking.dto;

import com.novasys.school.entity.enums.AttendanceStatus;
import com.novasys.school.entity.enums.TripType;

/**
 * One running trip a parent's child is on: what the live map needs to draw it. Holds nothing about
 * the other children on the bus.
 *
 * @param attendanceStatus null when the trip has no attendance row for the child yet
 * @param homeLatitude     the child's own stop: pickup in the morning, drop-off in the afternoon
 * @param driverPhone      null when the driver has not saved one
 */
public record ChildTripResponse(
        Long tripId,
        TripType tripType,
        AttendanceStatus attendanceStatus,
        Long childId,
        String childName,
        Double homeLatitude,
        Double homeLongitude,
        String homeAddress,
        String school,
        Double schoolLatitude,
        Double schoolLongitude,
        String driverName,
        String driverPhone,
        String vehiclePlate,
        String vehicleMake,
        String vehicleModel
) {
}
