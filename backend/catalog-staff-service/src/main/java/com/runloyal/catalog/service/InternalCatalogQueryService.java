package com.runloyal.catalog.service;

import com.runloyal.catalog.domain.ServiceEntity;
import com.runloyal.catalog.domain.StaffAvailabilityEntity;
import com.runloyal.catalog.domain.StaffAvailabilityOverrideEntity;
import com.runloyal.catalog.domain.StaffEntity;
import com.runloyal.catalog.repository.ServiceRepository;
import com.runloyal.catalog.repository.ServiceStaffRepository;
import com.runloyal.catalog.repository.StaffAvailabilityOverrideRepository;
import com.runloyal.catalog.repository.StaffAvailabilityRepository;
import com.runloyal.catalog.repository.StaffRepository;
import com.runloyal.catalog.web.dto.CatalogNameMatchesResponse;
import com.runloyal.catalog.web.dto.InternalAvailabilityContextResponse;
import com.runloyal.common.exception.ResourceNotFoundException;
import com.runloyal.common.pagination.SearchPatterns;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class InternalCatalogQueryService {

    private final ServiceRepository serviceRepository;
    private final ServiceStaffRepository serviceStaffRepository;
    private final StaffRepository staffRepository;
    private final StaffAvailabilityRepository availabilityRepository;
    private final StaffAvailabilityOverrideRepository overrideRepository;

    @Transactional(readOnly = true)
    public CatalogNameMatchesResponse findNameMatches(UUID tenantId, String term) {
        String normalized = SearchPatterns.normalize(term);
        if (normalized == null) {
            return new CatalogNameMatchesResponse(List.of(), List.of());
        }
        String pattern = SearchPatterns.contains(normalized);
        return new CatalogNameMatchesResponse(
                serviceRepository.findIdsByTenantIdAndNameLike(tenantId, pattern),
                staffRepository.findIdsByTenantIdAndNameLike(tenantId, pattern)
        );
    }

    @Transactional(readOnly = true)
    public InternalAvailabilityContextResponse getAvailabilityContext(UUID tenantId, UUID serviceId, short dayOfWeek) {
        return buildAvailabilityContext(tenantId, serviceId, dayOfWeek, null);
    }

    /** Weekly windows for the date's weekday plus that date's overrides, all reported under the same weekday. */
    @Transactional(readOnly = true)
    public InternalAvailabilityContextResponse getAvailabilityContext(UUID tenantId, UUID serviceId, LocalDate date) {
        return buildAvailabilityContext(tenantId, serviceId, (short) date.getDayOfWeek().getValue(), date);
    }

    private InternalAvailabilityContextResponse buildAvailabilityContext(
            UUID tenantId, UUID serviceId, short dayOfWeek, LocalDate date) {
        ServiceEntity service = serviceRepository.findByIdAndTenantId(serviceId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));

        List<UUID> staffIds = serviceStaffRepository.findAllByTenantIdAndIdServiceId(tenantId, serviceId).stream()
                .map(ss -> ss.getId().getStaffId())
                .toList();

        if (staffIds.isEmpty()) {
            return new InternalAvailabilityContextResponse(
                    service.getId(), service.getName(), service.getDurationMinutes(), service.getStatus(), List.of());
        }

        List<StaffEntity> staffMembers = staffRepository.findAllByTenantIdAndIdIn(tenantId, staffIds);
        Map<UUID, List<InternalAvailabilityContextResponse.Window>> windowsByStaff = availabilityRepository
                .findAllByTenantIdAndStaffIdInAndDayOfWeek(tenantId, staffIds, dayOfWeek)
                .stream()
                .collect(Collectors.groupingBy(
                        StaffAvailabilityEntity::getStaffId,
                        Collectors.mapping(w -> new InternalAvailabilityContextResponse.Window(
                                w.getDayOfWeek(), w.getStartTime(), w.getEndTime(), w.getType()), Collectors.toList())
                ));
        Map<UUID, List<InternalAvailabilityContextResponse.Window>> overridesByStaff = date == null
                ? Map.of()
                : overrideRepository.findAllByTenantIdAndStaffIdInAndDate(tenantId, staffIds, date).stream()
                        .collect(Collectors.groupingBy(
                                StaffAvailabilityOverrideEntity::getStaffId,
                                Collectors.mapping(o -> new InternalAvailabilityContextResponse.Window(
                                        dayOfWeek, o.getStartTime(), o.getEndTime(), o.getType()), Collectors.toList())
                        ));

        List<InternalAvailabilityContextResponse.StaffContext> staffContexts = staffMembers.stream()
                .map(s -> new InternalAvailabilityContextResponse.StaffContext(
                        s.getId(),
                        s.getName(),
                        s.getEmail(),
                        s.getStatus(),
                        Stream.concat(
                                windowsByStaff.getOrDefault(s.getId(), List.of()).stream(),
                                overridesByStaff.getOrDefault(s.getId(), List.of()).stream()
                        ).toList()
                ))
                .toList();

        return new InternalAvailabilityContextResponse(
                service.getId(), service.getName(), service.getDurationMinutes(), service.getStatus(), staffContexts);
    }
}
