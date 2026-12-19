package com.runloyal.catalog.repository;

import com.runloyal.catalog.domain.ServiceStaffEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ServiceStaffRepository extends JpaRepository<ServiceStaffEntity, ServiceStaffEntity.ServiceStaffId> {
    List<ServiceStaffEntity> findAllByTenantIdAndIdServiceId(UUID tenantId, UUID serviceId);
    List<ServiceStaffEntity> findAllByTenantIdAndIdStaffId(UUID tenantId, UUID staffId);
    List<ServiceStaffEntity> findAllByTenantIdAndIdServiceIdIn(UUID tenantId, Collection<UUID> serviceIds);
    List<ServiceStaffEntity> findAllByTenantIdAndIdStaffIdIn(UUID tenantId, Collection<UUID> staffIds);
    boolean existsByTenantIdAndIdServiceIdAndIdStaffId(UUID tenantId, UUID serviceId, UUID staffId);
    void deleteByTenantIdAndIdServiceIdAndIdStaffId(UUID tenantId, UUID serviceId, UUID staffId);
}
