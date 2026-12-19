package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.AvailabilityType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

public record AvailabilityWindowRequest(
        @Min(1) @Max(7) short dayOfWeek,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotNull AvailabilityType type
) {}
