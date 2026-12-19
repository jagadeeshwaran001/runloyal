package com.runloyal.common.security;

import java.util.Optional;

/**
 * Dependency Inversion port for resolving an authenticated Okta subject
 * into a server-trusted {@link TenantPrincipal}.
 */
@FunctionalInterface
public interface TenantIdentityPort {
    Optional<TenantPrincipal> resolveByOktaSubject(String oktaSubject);
}
