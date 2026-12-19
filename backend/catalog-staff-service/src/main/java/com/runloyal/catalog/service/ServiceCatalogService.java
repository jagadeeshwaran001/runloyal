package com.runloyal.catalog.service;

import com.runloyal.catalog.domain.OutboxEventEntity;
import com.runloyal.catalog.domain.ServiceEntity;
import com.runloyal.catalog.domain.ServiceStaffEntity;
import com.runloyal.catalog.query.CatalogSpecifications;
import com.runloyal.catalog.query.StatusCounts;
import com.runloyal.catalog.repository.OutboxEventRepository;
import com.runloyal.catalog.repository.ServiceRepository;
import com.runloyal.catalog.repository.ServiceStaffRepository;
import com.runloyal.catalog.repository.StaffRepository;
import com.runloyal.catalog.web.dto.ServiceRequest;
import com.runloyal.catalog.web.dto.ServiceResponse;
import com.runloyal.catalog.web.dto.ServiceSearchRequest;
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
public class ServiceCatalogService {

    private final ServiceRepository serviceRepository;
    private final StaffRepository staffRepository;
    private final ServiceStaffRepository serviceStaffRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<ServiceResponse> listServices(UUID tenantId) {
        return toResponses(tenantId, serviceRepository.findAllByTenantIdOrderByNameAsc(tenantId));
    }

    @Transactional(readOnly = true)
    public CursorPage<ServiceResponse> searchServices(UUID tenantId, ServiceSearchRequest request) {
        if (request.category() != null && request.category().length() > SearchPatterns.MAX_TERM_LENGTH) {
            throw new ValidationException("category must be at most " + SearchPatterns.MAX_TERM_LENGTH + " characters");
        }
        Specification<ServiceEntity> baseFilter = Specification.allOf(
                CatalogSpecifications.belongsToTenant(tenantId),
                CatalogSpecifications.serviceMatches(SearchPatterns.normalize(request.search())),
                CatalogSpecifications.hasCategory(request.category()),
                CatalogSpecifications.assignedToStaff(tenantId, request.staffId())
        );
        CursorPage<ServiceEntity> page = KeysetPaginator.fetch(
                entityManager,
                ServiceEntity.class,
                baseFilter.and(CatalogSpecifications.hasStatus(request.status())),
                KeysetPageRequest.of(request.sort(), request.direction(), request.cursor(), request.limit())
        );
        return page.map(services -> toResponses(tenantId, services))
                .withCounts(StatusCounts.of(serviceRepository, baseFilter));
    }

    @Transactional(readOnly = true)
    public ServiceResponse getService(UUID tenantId, UUID serviceId) {
        ServiceEntity service = serviceRepository.findByIdAndTenantId(serviceId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));
        return ServiceResponse.from(service, assignedStaffIds(tenantId, serviceId));
    }

    @Transactional
    public ServiceResponse createService(UUID tenantId, ServiceRequest request) {
        ServiceEntity entity = new ServiceEntity(
                UUID.randomUUID(), tenantId, request.name(), request.description(),
                request.category(), request.durationMinutes(), request.price(), request.status()
        );
        serviceRepository.save(entity);
        return ServiceResponse.from(entity, List.of());
    }

    @Transactional
    public ServiceResponse updateService(UUID tenantId, UUID serviceId, ServiceRequest request) {
        ServiceEntity entity = serviceRepository.findByIdAndTenantId(serviceId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));
        entity.update(request.name(), request.description(), request.category(),
                request.durationMinutes(), request.price(), request.status());
        serviceRepository.save(entity);
        outboxEventRepository.save(new OutboxEventEntity(
                tenantId, "SERVICE", serviceId, "SERVICE_UPDATED",
                "{\"serviceId\":\"" + serviceId + "\",\"durationMinutes\":" + request.durationMinutes() + "}"
        ));
        return ServiceResponse.from(entity, assignedStaffIds(tenantId, serviceId));
    }

    @Transactional
    public void deactivateService(UUID tenantId, UUID serviceId) {
        ServiceEntity entity = serviceRepository.findByIdAndTenantId(serviceId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));
        entity.deactivate();
        serviceRepository.save(entity);
    }

    @Transactional
    public void assignStaff(UUID tenantId, UUID serviceId, UUID staffId) {
        serviceRepository.findByIdAndTenantId(serviceId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));
        staffRepository.findByIdAndTenantId(staffId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff not found"));

        if (!serviceStaffRepository.existsByTenantIdAndIdServiceIdAndIdStaffId(tenantId, serviceId, staffId)) {
            serviceStaffRepository.save(new ServiceStaffEntity(tenantId, serviceId, staffId));
        }
    }

    @Transactional
    public void unassignStaff(UUID tenantId, UUID serviceId, UUID staffId) {
        serviceRepository.findByIdAndTenantId(serviceId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));
        serviceStaffRepository.deleteByTenantIdAndIdServiceIdAndIdStaffId(tenantId, serviceId, staffId);
    }

    private List<ServiceResponse> toResponses(UUID tenantId, List<ServiceEntity> services) {
        if (services.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<UUID>> staffByService = serviceStaffRepository
                .findAllByTenantIdAndIdServiceIdIn(tenantId, services.stream().map(ServiceEntity::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(
                        ss -> ss.getId().getServiceId(),
                        Collectors.mapping(ss -> ss.getId().getStaffId(), Collectors.toList())
                ));
        return services.stream()
                .map(s -> ServiceResponse.from(s, staffByService.getOrDefault(s.getId(), List.of())))
                .toList();
    }

    private List<UUID> assignedStaffIds(UUID tenantId, UUID serviceId) {
        return serviceStaffRepository.findAllByTenantIdAndIdServiceId(tenantId, serviceId).stream()
                .map(ss -> ss.getId().getStaffId())
                .toList();
    }
}
