package com.runloyal.common.security;

import com.runloyal.common.exception.ForbiddenTenantException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Optional;
import java.util.UUID;

/**
 * Thread-scoped holder for the server-resolved {@link TenantPrincipal}.
 * Always cleared in a finally block by {@link JwtTenantContextFilter} and
 * {@link com.runloyal.common.concurrency.ContextPropagatingTaskDecorator}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TenantContextHolder {

    private static final ThreadLocal<TenantPrincipal> CONTEXT = new ThreadLocal<>();

    public static void set(TenantPrincipal principal) {
        if (principal == null) {
            CONTEXT.remove();
        } else {
            CONTEXT.set(principal);
        }
    }

    public static Optional<TenantPrincipal> get() {
        return Optional.ofNullable(CONTEXT.get());
    }

    public static TenantPrincipal require() {
        TenantPrincipal principal = CONTEXT.get();
        if (principal == null) {
            throw new ForbiddenTenantException("Tenant context is not established for this request");
        }
        return principal;
    }

    public static UUID requireTenantId() {
        return require().tenantId();
    }

    public static void clear() {
        CONTEXT.remove();
    }
}
