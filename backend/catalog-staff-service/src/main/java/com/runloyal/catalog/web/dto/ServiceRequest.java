package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.ResourceStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ServiceRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 1000) String description,
        @NotBlank @Size(max = 80) String category,
        @Min(1) int durationMinutes,
        @NotNull @DecimalMin("0.00") BigDecimal price,
        @NotNull ResourceStatus status
) {}
