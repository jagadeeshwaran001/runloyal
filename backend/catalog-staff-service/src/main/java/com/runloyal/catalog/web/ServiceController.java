package com.runloyal.catalog.web;

import com.runloyal.catalog.service.ServiceCatalogService;
import com.runloyal.catalog.web.dto.ServiceRequest;
import com.runloyal.catalog.web.dto.ServiceResponse;
import com.runloyal.catalog.web.dto.ServiceSearchRequest;
import com.runloyal.common.pagination.CursorPage;
import com.runloyal.common.security.TenantContextHolder;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/services")
@RequiredArgsConstructor
public class ServiceController {

    private final ServiceCatalogService serviceCatalogService;

    @GetMapping
    public List<ServiceResponse> list() {
        return serviceCatalogService.listServices(TenantContextHolder.requireTenantId());
    }

    @GetMapping("/search")
    public CursorPage<ServiceResponse> search(ServiceSearchRequest request) {
        return serviceCatalogService.searchServices(TenantContextHolder.requireTenantId(), request);
    }

    @GetMapping("/{id}")
    public ServiceResponse get(@PathVariable UUID id) {
        return serviceCatalogService.getService(TenantContextHolder.requireTenantId(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public ServiceResponse create(@Valid @RequestBody ServiceRequest request) {
        return serviceCatalogService.createService(TenantContextHolder.requireTenantId(), request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public ServiceResponse update(@PathVariable UUID id, @Valid @RequestBody ServiceRequest request) {
        return serviceCatalogService.updateService(TenantContextHolder.requireTenantId(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public void deactivate(@PathVariable UUID id) {
        serviceCatalogService.deactivateService(TenantContextHolder.requireTenantId(), id);
    }

    @PostMapping("/{serviceId}/staff/{staffId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public void assignStaff(@PathVariable UUID serviceId, @PathVariable UUID staffId) {
        serviceCatalogService.assignStaff(TenantContextHolder.requireTenantId(), serviceId, staffId);
    }

    @DeleteMapping("/{serviceId}/staff/{staffId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public void unassignStaff(@PathVariable UUID serviceId, @PathVariable UUID staffId) {
        serviceCatalogService.unassignStaff(TenantContextHolder.requireTenantId(), serviceId, staffId);
    }
}
