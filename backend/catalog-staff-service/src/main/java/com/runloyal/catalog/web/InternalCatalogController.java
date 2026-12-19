package com.runloyal.catalog.web;

import com.runloyal.catalog.service.InternalCatalogQueryService;
import com.runloyal.catalog.web.dto.CatalogNameMatchesResponse;
import com.runloyal.catalog.web.dto.InternalAvailabilityContextResponse;
import com.runloyal.common.exception.ValidationException;
import com.runloyal.common.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Service-to-service read endpoints. Callers relay the end user's access token, so the
 * tenant is always taken from the authenticated principal, never from request parameters.
 */
@RestController
@RequestMapping("/internal/catalog")
@RequiredArgsConstructor
public class InternalCatalogController {

    private final InternalCatalogQueryService queryService;

    @GetMapping("/availability-context")
    public InternalAvailabilityContextResponse getAvailabilityContext(
            @RequestParam UUID serviceId,
            @RequestParam(required = false) Short dayOfWeek,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        if (date == null && dayOfWeek == null) {
            throw new ValidationException("Either 'date' or 'dayOfWeek' is required");
        }
        UUID tenantId = TenantContextHolder.requireTenantId();
        return date != null
                ? queryService.getAvailabilityContext(tenantId, serviceId, date)
                : queryService.getAvailabilityContext(tenantId, serviceId, dayOfWeek);
    }

    @GetMapping("/name-matches")
    public CatalogNameMatchesResponse findNameMatches(@RequestParam String term) {
        return queryService.findNameMatches(TenantContextHolder.requireTenantId(), term);
    }
}
