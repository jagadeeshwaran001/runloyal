package com.runloyal.common.security;

import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable server-resolved tenant and user identity derived from a validated Okta JWT.
 */
public record TenantPrincipal(
        UUID userId,
        UUID tenantId,
        String tenantName,
        String oktaSubject,
        String email,
        String fullName,
        UserRole role,
        ZoneId timezone
) {
    public TenantPrincipal {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(oktaSubject, "oktaSubject must not be null");
        Objects.requireNonNull(role, "role must not be null");
        Objects.requireNonNull(timezone, "timezone must not be null");
    }

    public boolean isAdmin() {
        return role == UserRole.TENANT_ADMIN;
    }
}
