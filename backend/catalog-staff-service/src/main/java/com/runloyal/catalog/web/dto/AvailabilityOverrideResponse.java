package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.AvailabilityType;
import com.runloyal.catalog.domain.StaffAvailabilityOverrideEntity;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record AvailabilityOverrideResponse(
        UUID id,
        UUID staffId,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        AvailabilityType type
) {
    public static AvailabilityOverrideResponse from(StaffAvailabilityOverrideEntity e) {
        return new AvailabilityOverrideResponse(
                e.getId(), e.getStaffId(), e.getDate(), e.getStartTime(), e.getEndTime(), e.getType()
        );
    }
}
