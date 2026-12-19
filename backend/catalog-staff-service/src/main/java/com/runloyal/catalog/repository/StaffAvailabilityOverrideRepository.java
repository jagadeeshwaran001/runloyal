package com.runloyal.catalog.repository;

import com.runloyal.catalog.domain.StaffAvailabilityOverrideEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StaffAvailabilityOverrideRepository extends JpaRepository<StaffAvailabilityOverrideEntity, UUID> {
    List<StaffAvailabilityOverrideEntity> findAllByTenantIdAndStaffIdAndDateBetweenOrderByDateAscStartTimeAsc(
            UUID tenantId, UUID staffId, LocalDate from, LocalDate to);

    List<StaffAvailabilityOverrideEntity> findAllByTenantIdAndStaffIdInAndDate(
            UUID tenantId, Collection<UUID> staffIds, LocalDate date);

    Optional<StaffAvailabilityOverrideEntity> findByIdAndTenantIdAndStaffId(UUID id, UUID tenantId, UUID staffId);
}
