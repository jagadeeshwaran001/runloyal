package com.runloyal.catalog.service;

import com.runloyal.catalog.domain.AvailabilityType;
import com.runloyal.catalog.domain.OutboxEventEntity;
import com.runloyal.catalog.domain.ResourceStatus;
import com.runloyal.catalog.domain.StaffAvailabilityEntity;
import com.runloyal.catalog.domain.StaffEntity;
import com.runloyal.catalog.query.CatalogSpecifications;
import com.runloyal.catalog.query.StatusCounts;
import com.runloyal.catalog.repository.OutboxEventRepository;
import com.runloyal.catalog.repository.ServiceStaffRepository;
import com.runloyal.catalog.repository.StaffAvailabilityRepository;
import com.runloyal.catalog.repository.StaffRepository;
import com.runloyal.catalog.web.dto.AvailabilityWindowRequest;
import com.runloyal.catalog.web.dto.AvailabilityWindowResponse;
import com.runloyal.catalog.web.dto.StaffRequest;
import com.runloyal.catalog.web.dto.StaffResponse;
import com.runloyal.catalog.web.dto.StaffSearchRequest;
import com.runloyal.common.exception.ConflictException;
import com.runloyal.common.exception.ResourceNotFoundException;
import com.runloyal.common.exception.ValidationException;
import com.runloyal.common.pagination.CursorPage;
import com.runloyal.common.pagination.KeysetPageRequest;
import com.runloyal.common.pagination.KeysetPaginator;
import com.runloyal.common.pagination.SearchPatterns;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StaffManagementService {

    private final StaffRepository staffRepository;
    private final ServiceStaffRepository serviceStaffRepository;
    private final StaffAvailabilityRepository availabilityRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<StaffResponse> listStaff(UUID tenantId) {
        return toResponses(tenantId, staffRepository.findAllByTenantIdOrderByNameAsc(tenantId));
    }

    @Transactional(readOnly = true)
    public CursorPage<StaffResponse> searchStaff(UUID tenantId, StaffSearchRequest request) {
        Specification<StaffEntity> baseFilter = Specification.allOf(
                CatalogSpecifications.belongsToTenant(tenantId),
                CatalogSpecifications.staffMatches(SearchPatterns.normalize(request.search()))
        );
        CursorPage<StaffEntity> page = KeysetPaginator.fetch(
                entityManager,
                StaffEntity.class,
                baseFilter.and(CatalogSpecifications.hasStatus(request.status())),
                KeysetPageRequest.of(request.sort(), request.direction(), request.cursor(), request.limit())
        );
        return page.map(staff -> toResponses(tenantId, staff))
                .withCounts(StatusCounts.of(staffRepository, baseFilter));
    }

    @Transactional(readOnly = true)
    public StaffResponse getStaff(UUID tenantId, UUID staffId) {
        StaffEntity staff = staffRepository.findByIdAndTenantId(staffId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));
        return StaffResponse.from(staff, assignedServiceIds(tenantId, staffId));
    }

    @Transactional
    public StaffResponse createStaff(UUID tenantId, StaffRequest request) {
        StaffEntity entity = new StaffEntity(UUID.randomUUID(), tenantId, request.name(), request.email(), request.status());
        staffRepository.save(entity);
        return StaffResponse.from(entity, List.of());
    }

    @Transactional
    public StaffResponse updateStaff(UUID tenantId, UUID staffId, StaffRequest request) {
        StaffEntity entity = staffRepository.findByIdAndTenantId(staffId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));
        entity.update(request.name(), request.email(), request.status());
        staffRepository.save(entity);
        if (request.status() == ResourceStatus.INACTIVE) {
            outboxEventRepository.save(new OutboxEventEntity(
                    tenantId, "STAFF", staffId, "STAFF_DEACTIVATED",
                    "{\"staffId\":\"" + staffId + "\"}"
            ));
        }
        return StaffResponse.from(entity, assignedServiceIds(tenantId, staffId));
    }

    @Transactional(readOnly = true)
    public List<AvailabilityWindowResponse> getAvailability(UUID tenantId, UUID staffId) {
        staffRepository.findByIdAndTenantId(staffId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));
        return availabilityRepository.findAllByTenantIdAndStaffIdOrderByDayOfWeekAscStartTimeAsc(tenantId, staffId)
                .stream().map(AvailabilityWindowResponse::from).toList();
    }

    @Transactional
    public AvailabilityWindowResponse addAvailability(UUID tenantId, UUID staffId, AvailabilityWindowRequest request) {
        if (!request.startTime().isBefore(request.endTime())) {
            throw new ValidationException("Availability startTime must be strictly before endTime");
        }

        // Row lock serializes concurrent window edits for this staff member so the
        // check-then-insert below cannot admit two overlapping windows.
        staffRepository.lockByIdAndTenantId(staffId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));

        List<StaffAvailabilityEntity> sameDay = availabilityRepository
                .findAllByTenantIdAndStaffIdInAndDayOfWeek(tenantId, List.of(staffId), request.dayOfWeek());
        boolean isWorking = request.type() == AvailabilityType.WORKING;

        boolean overlaps = sameDay.stream()
                .filter(w -> (w.getType() == AvailabilityType.WORKING) == isWorking)
                .anyMatch(w -> w.getStartTime().isBefore(request.endTime()) && w.getEndTime().isAfter(request.startTime()));
        if (overlaps) {
            throw new ConflictException("AVAILABILITY_OVERLAP", isWorking
                    ? "Overlapping WORKING window on day " + request.dayOfWeek()
                    : "Overlapping BREAK/UNAVAILABLE window on day " + request.dayOfWeek());
        }

        if (!isWorking) {
            boolean insideWorking = sameDay.stream()
                    .filter(w -> w.getType() == AvailabilityType.WORKING)
                    .anyMatch(w -> !w.getStartTime().isAfter(request.startTime()) && !w.getEndTime().isBefore(request.endTime()));
            if (!insideWorking) {
                throw new ValidationException(request.type() + " window must fall entirely within a WORKING window on day "
                        + request.dayOfWeek());
            }
        }

        StaffAvailabilityEntity entity = new StaffAvailabilityEntity(
                UUID.randomUUID(), tenantId, staffId, request.dayOfWeek(),
                request.startTime(), request.endTime(), request.type()
        );
        availabilityRepository.save(entity);
        return AvailabilityWindowResponse.from(entity);
    }

    @Transactional
    public void deleteAvailability(UUID tenantId, UUID staffId, UUID windowId) {
        staffRepository.lockByIdAndTenantId(staffId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));
        StaffAvailabilityEntity entity = availabilityRepository.findByIdAndTenantIdAndStaffId(windowId, tenantId, staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Availability window not found"));
        if (entity.getType() == AvailabilityType.WORKING) {
            boolean hasNestedWindows = availabilityRepository
                    .findAllByTenantIdAndStaffIdInAndDayOfWeek(tenantId, List.of(staffId), entity.getDayOfWeek()).stream()
                    .anyMatch(w -> w.getType() != AvailabilityType.WORKING
                            && !w.getStartTime().isBefore(entity.getStartTime())
                            && !w.getEndTime().isAfter(entity.getEndTime()));
            if (hasNestedWindows) {
                throw new ConflictException("AVAILABILITY_IN_USE",
                        "Remove the BREAK/UNAVAILABLE windows inside this WORKING window first");
            }
        }
        availabilityRepository.delete(entity);
    }

    private List<StaffResponse> toResponses(UUID tenantId, List<StaffEntity> staff) {
        if (staff.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<UUID>> servicesByStaff = serviceStaffRepository
                .findAllByTenantIdAndIdStaffIdIn(tenantId, staff.stream().map(StaffEntity::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(
                        ss -> ss.getId().getStaffId(),
                        Collectors.mapping(ss -> ss.getId().getServiceId(), Collectors.toList())
                ));
        return staff.stream()
                .map(s -> StaffResponse.from(s, servicesByStaff.getOrDefault(s.getId(), List.of())))
                .toList();
    }

    private List<UUID> assignedServiceIds(UUID tenantId, UUID staffId) {
        return serviceStaffRepository.findAllByTenantIdAndIdStaffId(tenantId, staffId).stream()
                .map(ss -> ss.getId().getServiceId())
                .toList();
    }
}
