package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.AvailabilityType;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

public record AvailabilityOverrideRequest(
        @NotNull LocalDate date,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotNull AvailabilityType type
) {}
