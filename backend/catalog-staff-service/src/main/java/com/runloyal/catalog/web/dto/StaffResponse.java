package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.ResourceStatus;
import com.runloyal.catalog.domain.StaffEntity;

import java.util.List;
import java.util.UUID;

public record StaffResponse(
        UUID id,
        UUID tenantId,
        String name,
        String email,
        ResourceStatus status,
        List<UUID> assignedServiceIds
) {
    public static StaffResponse from(StaffEntity e, List<UUID> assignedServiceIds) {
        return new StaffResponse(e.getId(), e.getTenantId(), e.getName(), e.getEmail(), e.getStatus(), assignedServiceIds);
    }
}
