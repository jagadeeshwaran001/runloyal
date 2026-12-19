package com.runloyal.booking.domain;

import com.runloyal.common.exception.ConflictException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bookings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    @Column(name = "staff_id", nullable = false)
    private UUID staffId;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BookingStatus status;

    @Column(name = "customer_name", nullable = false, length = 120)
    private String customerName;

    @Column(name = "pet_name", length = 120)
    private String petName;

    @Column
    private String notes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    BookingEntity(UUID id, UUID tenantId, UUID serviceId, UUID staffId,
                  Instant startAt, Instant endAt, String customerName, String petName, String notes) {
        this.id = id;
        this.tenantId = tenantId;
        this.serviceId = serviceId;
        this.staffId = staffId;
        this.startAt = startAt;
        this.endAt = endAt;
        this.status = BookingStatus.CONFIRMED;
        this.customerName = customerName;
        this.petName = petName;
        this.notes = notes;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void cancel() {
        if (this.status == BookingStatus.CANCELLED) {
            throw new ConflictException("BOOKING_ALREADY_CANCELLED", "Booking is already cancelled");
        }
        this.status = BookingStatus.CANCELLED;
        this.updatedAt = Instant.now();
    }
}
