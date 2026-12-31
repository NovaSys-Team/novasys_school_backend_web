package com.novasys.school.tracking.dto;

import com.novasys.school.tracking.entity.enums.StopType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RouteStopDTO {

    private Long id;
    private Long routeId;
    private Long studentId;
    private String studentName;
    private StopType stopType;
    private Double latitude;
    private Double longitude;
    private String address;
    private int stopOrder;
    private boolean isActive;
}
