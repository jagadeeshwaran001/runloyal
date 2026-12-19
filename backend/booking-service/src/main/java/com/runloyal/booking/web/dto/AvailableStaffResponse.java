package com.runloyal.booking.web.dto;

import java.util.UUID;

public record AvailableStaffResponse(
        UUID id,
        UUID tenantId,
        String name,
        String email,
        String status
) {}
