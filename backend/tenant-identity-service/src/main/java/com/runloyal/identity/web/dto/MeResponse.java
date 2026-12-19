package com.runloyal.identity.web.dto;

import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.common.security.UserRole;

import java.util.UUID;

public record MeResponse(
        UUID userId,
        UUID tenantId,
        String tenantName,
        String timezone,
        String email,
        String fullName,
        UserRole role
) {
    public static MeResponse from(TenantPrincipal principal) {
        return new MeResponse(
                principal.userId(),
                principal.tenantId(),
                principal.tenantName(),
                principal.timezone().getId(),
                principal.email(),
                principal.fullName(),
                principal.role()
        );
    }
}
