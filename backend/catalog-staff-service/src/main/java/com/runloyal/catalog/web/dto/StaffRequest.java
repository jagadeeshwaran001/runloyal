package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.ResourceStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StaffRequest(
        @NotBlank @Size(max = 120) String name,
        @Email @Size(max = 255) String email,
        @NotNull ResourceStatus status
) {}
