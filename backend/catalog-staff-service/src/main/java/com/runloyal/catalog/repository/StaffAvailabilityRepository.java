package com.runloyal.catalog.repository;

import com.runloyal.catalog.domain.AvailabilityType;
import com.runloyal.catalog.domain.StaffAvailabilityEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StaffAvailabilityRepository extends JpaRepository<StaffAvailabilityEntity, UUID> {
    List<StaffAvailabilityEntity> findAllByTenantIdAndStaffIdOrderByDayOfWeekAscStartTimeAsc(UUID tenantId, UUID staffId);
    List<StaffAvailabilityEntity> findAllByTenantIdAndStaffIdAndDayOfWeekAndType(UUID tenantId, UUID staffId, short dayOfWeek, AvailabilityType type);
    List<StaffAvailabilityEntity> findAllByTenantIdAndStaffIdInAndDayOfWeek(UUID tenantId, Collection<UUID> staffIds, short dayOfWeek);
    Optional<StaffAvailabilityEntity> findByIdAndTenantIdAndStaffId(UUID id, UUID tenantId, UUID staffId);
}
