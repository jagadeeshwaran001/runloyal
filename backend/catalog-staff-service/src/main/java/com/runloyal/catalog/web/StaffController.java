package com.runloyal.catalog.web;

import com.runloyal.catalog.service.StaffAvailabilityOverrideService;
import com.runloyal.catalog.service.StaffManagementService;
import com.runloyal.catalog.web.dto.AvailabilityOverrideRequest;
import com.runloyal.catalog.web.dto.AvailabilityOverrideResponse;
import com.runloyal.catalog.web.dto.AvailabilityWindowRequest;
import com.runloyal.catalog.web.dto.AvailabilityWindowResponse;
import com.runloyal.catalog.web.dto.StaffRequest;
import com.runloyal.catalog.web.dto.StaffResponse;
import com.runloyal.catalog.web.dto.StaffSearchRequest;
import com.runloyal.common.pagination.CursorPage;
import com.runloyal.common.security.TenantContextHolder;
import com.runloyal.common.security.TenantPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/staff")
@RequiredArgsConstructor
public class StaffController {

    private final StaffManagementService staffService;
    private final StaffAvailabilityOverrideService overrideService;

    @GetMapping
    public List<StaffResponse> list() {
        return staffService.listStaff(TenantContextHolder.requireTenantId());
    }

    @GetMapping("/search")
    public CursorPage<StaffResponse> search(StaffSearchRequest request) {
        return staffService.searchStaff(TenantContextHolder.requireTenantId(), request);
    }

    @GetMapping("/{id}")
    public StaffResponse get(@PathVariable UUID id) {
        return staffService.getStaff(TenantContextHolder.requireTenantId(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public StaffResponse create(@Valid @RequestBody StaffRequest request) {
        return staffService.createStaff(TenantContextHolder.requireTenantId(), request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public StaffResponse update(@PathVariable UUID id, @Valid @RequestBody StaffRequest request) {
        return staffService.updateStaff(TenantContextHolder.requireTenantId(), id, request);
    }

    @GetMapping("/{id}/availability")
    public List<AvailabilityWindowResponse> getAvailability(@PathVariable UUID id) {
        return staffService.getAvailability(TenantContextHolder.requireTenantId(), id);
    }

    @PostMapping("/{id}/availability")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public AvailabilityWindowResponse addAvailability(
            @PathVariable UUID id,
            @Valid @RequestBody AvailabilityWindowRequest request
    ) {
        return staffService.addAvailability(TenantContextHolder.requireTenantId(), id, request);
    }

    @DeleteMapping("/{id}/availability/{windowId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public void deleteAvailability(@PathVariable UUID id, @PathVariable UUID windowId) {
        staffService.deleteAvailability(TenantContextHolder.requireTenantId(), id, windowId);
    }

    @GetMapping("/{id}/availability/overrides")
    public List<AvailabilityOverrideResponse> getOverrides(
            @PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return overrideService.getOverrides(TenantContextHolder.requireTenantId(), id, from, to);
    }

    @PostMapping("/{id}/availability/overrides")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public AvailabilityOverrideResponse addOverride(
            @PathVariable UUID id,
            @Valid @RequestBody AvailabilityOverrideRequest request
    ) {
        TenantPrincipal principal = TenantContextHolder.require();
        return overrideService.addOverride(principal.tenantId(), principal.timezone(), id, request);
    }

    @DeleteMapping("/{id}/availability/overrides/{overrideId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public void deleteOverride(@PathVariable UUID id, @PathVariable UUID overrideId) {
        TenantPrincipal principal = TenantContextHolder.require();
        overrideService.deleteOverride(principal.tenantId(), principal.timezone(), id, overrideId);
    }
}
