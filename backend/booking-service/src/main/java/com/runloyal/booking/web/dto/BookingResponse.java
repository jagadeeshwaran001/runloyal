package com.runloyal.booking.web.dto;

import com.runloyal.booking.domain.BookingEntity;
import com.runloyal.booking.domain.BookingStatus;

import java.time.Instant;
import java.util.UUID;

public record BookingResponse(
        UUID id,
        UUID tenantId,
        UUID serviceId,
        UUID staffId,
        Instant startAt,
        Instant endAt,
        BookingStatus status,
        String customerName,
        String petName,
        String notes
) {
    public static BookingResponse from(BookingEntity e) {
        return new BookingResponse(
                e.getId(), e.getTenantId(), e.getServiceId(), e.getStaffId(),
                e.getStartAt(), e.getEndAt(), e.getStatus(),
                e.getCustomerName(), e.getPetName(), e.getNotes()
        );
    }
}
