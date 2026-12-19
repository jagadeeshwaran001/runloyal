package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.AvailabilityType;
import com.runloyal.catalog.domain.StaffAvailabilityEntity;

import java.time.LocalTime;
import java.util.UUID;

public record AvailabilityWindowResponse(
        UUID id,
        UUID staffId,
        short dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        AvailabilityType type
) {
    public static AvailabilityWindowResponse from(StaffAvailabilityEntity e) {
        return new AvailabilityWindowResponse(
                e.getId(), e.getStaffId(), e.getDayOfWeek(), e.getStartTime(), e.getEndTime(), e.getType()
        );
    }
}
