package com.runloyal.booking.adapter;

import com.runloyal.booking.port.CatalogQueryPort;
import com.runloyal.common.exception.ResourceNotFoundException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.UUID;

/**
 * catalog-staff-service derives the tenant from the relayed access token, so {@code tenantId}
 * is not sent on the wire; it always equals the caller's server-resolved tenant.
 */
@Component
public class RemoteCatalogAdapter implements CatalogQueryPort {

    private final RestClient restClient;
    private final String catalogServiceUrl;

    public RemoteCatalogAdapter(
            RestClient.Builder restClientBuilder,
            @Value("${app.catalog-service-url:http://catalog-staff-service}") String catalogServiceUrl
    ) {
        this.restClient = restClientBuilder.build();
        this.catalogServiceUrl = catalogServiceUrl;
    }

    @Override
    @CircuitBreaker(name = "catalogService")
    @RateLimiter(name = "catalogService")
    public CatalogAvailabilityContext getAvailabilityContext(UUID tenantId, UUID serviceId, LocalDate date) {
        try {
            CatalogAvailabilityContext ctx = restClient.get()
                    .uri(catalogServiceUrl + "/internal/catalog/availability-context?serviceId={s}&date={d}",
                            serviceId, date)
                    .retrieve()
                    .body(CatalogAvailabilityContext.class);
            if (ctx == null) {
                throw new ResourceNotFoundException("Service not found");
            }
            return ctx;
        } catch (HttpClientErrorException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
                throw new ResourceNotFoundException("Service not found");
            }
            throw ex;
        }
    }

    @Override
    @CircuitBreaker(name = "catalogService")
    @RateLimiter(name = "catalogService")
    public CatalogNameMatches findNameMatches(UUID tenantId, String term) {
        CatalogNameMatches matches = restClient.get()
                .uri(catalogServiceUrl + "/internal/catalog/name-matches?term={q}", term)
                .retrieve()
                .body(CatalogNameMatches.class);
        return matches == null ? CatalogNameMatches.NONE : matches;
    }
}
