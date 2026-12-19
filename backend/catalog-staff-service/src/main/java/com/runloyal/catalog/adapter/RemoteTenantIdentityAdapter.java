package com.runloyal.catalog.adapter;

import com.runloyal.common.security.TenantIdentityPort;
import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.common.security.UserRole;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@Component
public class RemoteTenantIdentityAdapter implements TenantIdentityPort {

    private static final int MAX_CACHED_SUBJECTS = 10_000;
    private static final String RESILIENCE_INSTANCE = "identityService";

    private final RestClient restClient;
    private final String identityServiceUrl;
    private final long cacheTtlSeconds;
    private final CircuitBreaker circuitBreaker;
    private final RateLimiter rateLimiter;
    private final ConcurrentHashMap<String, CachedEntry> cache = new ConcurrentHashMap<>();

    public RemoteTenantIdentityAdapter(
            RestClient.Builder restClientBuilder,
            CircuitBreakerRegistry circuitBreakerRegistry,
            RateLimiterRegistry rateLimiterRegistry,
            @Value("${app.identity-service-url:http://tenant-identity-service}") String identityServiceUrl,
            @Value("${app.identity-cache-ttl-seconds:30}") long cacheTtlSeconds
    ) {
        this.restClient = restClientBuilder.build();
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker(RESILIENCE_INSTANCE);
        this.rateLimiter = rateLimiterRegistry.rateLimiter(RESILIENCE_INSTANCE);
        this.identityServiceUrl = identityServiceUrl;
        this.cacheTtlSeconds = cacheTtlSeconds;
    }

    @Override
    public Optional<TenantPrincipal> resolveByOktaSubject(String oktaSubject) {
        Instant now = Instant.now();
        if (cacheTtlSeconds > 0) {
            CachedEntry existing = cache.get(oktaSubject);
            if (existing != null && existing.expiresAt().isAfter(now)) {
                return Optional.of(existing.principal());
            }
        }

        Supplier<Optional<TenantPrincipal>> guardedCall = CircuitBreaker.decorateSupplier(
                circuitBreaker,
                RateLimiter.decorateSupplier(rateLimiter, () -> fetchRemote(oktaSubject, now))
        );
        return guardedCall.get();
    }

    private Optional<TenantPrincipal> fetchRemote(String oktaSubject, Instant now) {
        try {
            RemotePrincipalDto dto = restClient.get()
                    .uri(identityServiceUrl + "/internal/users/by-subject/{subject}", oktaSubject)
                    .retrieve()
                    .body(RemotePrincipalDto.class);
            if (dto == null) {
                return Optional.empty();
            }
            TenantPrincipal principal = new TenantPrincipal(
                    dto.userId(), dto.tenantId(), dto.tenantName(), dto.oktaSubject(),
                    dto.email(), dto.fullName(), dto.role(), ZoneId.of(dto.timezone())
            );
            if (cacheTtlSeconds > 0) {
                if (cache.size() >= MAX_CACHED_SUBJECTS) {
                    cache.values().removeIf(entry -> !entry.expiresAt().isAfter(now));
                    if (cache.size() >= MAX_CACHED_SUBJECTS) {
                        cache.clear();
                    }
                }
                cache.put(oktaSubject, new CachedEntry(principal, now.plusSeconds(cacheTtlSeconds)));
            }
            return Optional.of(principal);
        } catch (HttpClientErrorException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND || ex.getStatusCode() == HttpStatus.FORBIDDEN) {
                cache.remove(oktaSubject);
                return Optional.empty();
            }
            throw ex;
        }
    }

    private record CachedEntry(TenantPrincipal principal, Instant expiresAt) {}

    private record RemotePrincipalDto(
            UUID userId, UUID tenantId, String tenantName, String oktaSubject,
            String email, String fullName, UserRole role, String timezone
    ) {}
}
