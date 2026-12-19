package com.runloyal.booking.port;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * DIP port isolating booking-service domain from catalog-staff-service HTTP DTOs.
 */
public interface CatalogQueryPort {

    /** Weekly windows for {@code date}'s weekday plus that date's overrides (tenant-local date). */
    CatalogAvailabilityContext getAvailabilityContext(UUID tenantId, UUID serviceId, LocalDate date);

    CatalogNameMatches findNameMatches(UUID tenantId, String term);

    record CatalogAvailabilityContext(
            UUID serviceId,
            String serviceName,
            int durationMinutes,
            String serviceStatus,
            List<StaffCandidate> assignedStaff
    ) {}

    record StaffCandidate(
            UUID staffId,
            String name,
            String email,
            String status,
            List<AvailabilityWindow> windows
    ) {}

    record AvailabilityWindow(
            short dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            String type
    ) {}

    record CatalogNameMatches(
            List<UUID> serviceIds,
            List<UUID> staffIds
    ) {
        public static final CatalogNameMatches NONE = new CatalogNameMatches(List.of(), List.of());
    }
}
