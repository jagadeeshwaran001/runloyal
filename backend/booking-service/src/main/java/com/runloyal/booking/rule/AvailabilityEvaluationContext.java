package com.runloyal.booking.rule;

import com.runloyal.booking.port.CatalogQueryPort;
import com.runloyal.common.time.TimeInterval;

import java.time.ZoneId;
import java.util.List;

public record AvailabilityEvaluationContext(
        CatalogQueryPort.CatalogAvailabilityContext catalogContext,
        CatalogQueryPort.StaffCandidate staff,
        TimeInterval candidateSlot,
        ZoneId tenantZone,
        List<TimeInterval> existingConfirmedBookings
) {}
