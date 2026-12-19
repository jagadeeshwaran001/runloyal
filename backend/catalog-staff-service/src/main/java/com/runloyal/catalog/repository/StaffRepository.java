package com.runloyal.catalog.repository;

import com.runloyal.catalog.domain.StaffEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StaffRepository extends JpaRepository<StaffEntity, UUID>, JpaSpecificationExecutor<StaffEntity> {
    List<StaffEntity> findAllByTenantIdOrderByNameAsc(UUID tenantId);
    Optional<StaffEntity> findByIdAndTenantId(UUID id, UUID tenantId);
    List<StaffEntity> findAllByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StaffEntity s WHERE s.id = :id AND s.tenantId = :tenantId")
    Optional<StaffEntity> lockByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    @Query("""
            SELECT s.id FROM StaffEntity s
            WHERE s.tenantId = :tenantId
              AND LOWER(s.name) LIKE :pattern ESCAPE '\\'
            """)
    List<UUID> findIdsByTenantIdAndNameLike(@Param("tenantId") UUID tenantId, @Param("pattern") String pattern);
}
