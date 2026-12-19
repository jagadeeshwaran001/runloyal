package com.runloyal.identity.web.dto;

import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.common.security.UserRole;

import java.util.UUID;

public record InternalPrincipalResponse(
        UUID userId,
        UUID tenantId,
        String tenantName,
        String oktaSubject,
        String email,
        String fullName,
        UserRole role,
        String timezone
) {
    public static InternalPrincipalResponse from(TenantPrincipal p) {
        return new InternalPrincipalResponse(
                p.userId(),
                p.tenantId(),
                p.tenantName(),
                p.oktaSubject(),
                p.email(),
                p.fullName(),
                p.role(),
                p.timezone().getId()
        );
    }
}
