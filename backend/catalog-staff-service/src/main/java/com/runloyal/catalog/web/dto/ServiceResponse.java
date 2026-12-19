package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.ResourceStatus;
import com.runloyal.catalog.domain.ServiceEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ServiceResponse(
        UUID id,
        UUID tenantId,
        String name,
        String description,
        String category,
        int durationMinutes,
        BigDecimal price,
        ResourceStatus status,
        List<UUID> assignedStaffIds
) {
    public static ServiceResponse from(ServiceEntity e, List<UUID> assignedStaffIds) {
        return new ServiceResponse(
                e.getId(), e.getTenantId(), e.getName(), e.getDescription(),
                e.getCategory(), e.getDurationMinutes(), e.getPrice(), e.getStatus(),
                assignedStaffIds
        );
    }
}
