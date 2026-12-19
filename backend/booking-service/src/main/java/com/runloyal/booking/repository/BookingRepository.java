package com.runloyal.booking.repository;

import com.runloyal.booking.domain.BookingEntity;
import com.runloyal.booking.domain.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<BookingEntity, UUID>, JpaSpecificationExecutor<BookingEntity> {

    Optional<BookingEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM BookingEntity b WHERE b.id = :id AND b.tenantId = :tenantId")
    Optional<BookingEntity> findForUpdate(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    @Query("""
            SELECT b FROM BookingEntity b
            WHERE b.tenantId = :tenantId
              AND b.startAt < :to
              AND b.endAt > :from
              AND (:serviceId IS NULL OR b.serviceId = :serviceId)
              AND (:staffId IS NULL OR b.staffId = :staffId)
            ORDER BY b.startAt ASC
            """)
    List<BookingEntity> findForCalendar(
            @Param("tenantId") UUID tenantId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("serviceId") UUID serviceId,
            @Param("staffId") UUID staffId
    );

    @Query("""
            SELECT b FROM BookingEntity b
            WHERE b.tenantId = :tenantId
              AND b.staffId IN :staffIds
              AND b.status = :status
              AND b.startAt < :endAt
              AND b.endAt > :startAt
            """)
    List<BookingEntity> findOverlappingBookings(
            @Param("tenantId") UUID tenantId,
            @Param("staffIds") Collection<UUID> staffIds,
            @Param("status") BookingStatus status,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt
    );
}
