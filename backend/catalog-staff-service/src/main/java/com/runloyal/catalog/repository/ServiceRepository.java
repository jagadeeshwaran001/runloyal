package com.runloyal.catalog.repository;

import com.runloyal.catalog.domain.ServiceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceRepository extends JpaRepository<ServiceEntity, UUID>, JpaSpecificationExecutor<ServiceEntity> {
    List<ServiceEntity> findAllByTenantIdOrderByNameAsc(UUID tenantId);
    Optional<ServiceEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    @Query("""
            SELECT s.id FROM ServiceEntity s
            WHERE s.tenantId = :tenantId
              AND LOWER(s.name) LIKE :pattern ESCAPE '\\'
            """)
    List<UUID> findIdsByTenantIdAndNameLike(@Param("tenantId") UUID tenantId, @Param("pattern") String pattern);
}
