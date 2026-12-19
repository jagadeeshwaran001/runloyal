package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.AvailabilityType;
import com.runloyal.catalog.domain.ResourceStatus;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record InternalAvailabilityContextResponse(
        UUID serviceId,
        String serviceName,
        int durationMinutes,
        ResourceStatus serviceStatus,
        List<StaffContext> assignedStaff
) {
    public record StaffContext(
            UUID staffId,
            String name,
            String email,
            ResourceStatus status,
            List<Window> windows
    ) {}

    public record Window(
            short dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            AvailabilityType type
    ) {}
}
