package com.runloyal.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "idempotency_records")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IdempotencyRecordEntity {

    @EmbeddedId
    private IdempotencyId id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public IdempotencyRecordEntity(UUID tenantId, String key, UUID bookingId) {
        this.id = new IdempotencyId(tenantId, key);
        this.bookingId = bookingId;
        this.createdAt = Instant.now();
    }

    @Embeddable
    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    @AllArgsConstructor
    public static class IdempotencyId implements Serializable {
        @Column(name = "tenant_id", nullable = false)
        private UUID tenantId;

        @Column(name = "idempotency_key", nullable = false, length = 128)
        private String idempotencyKey;
    }
}
