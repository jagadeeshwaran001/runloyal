package com.runloyal.booking.domain;

import com.runloyal.common.time.TimeInterval;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Factory pattern for creating validated Booking aggregates with derived UTC endAt.
 */
@Component
public class BookingFactory {

    public BookingEntity createConfirmed(
            UUID tenantId,
            UUID serviceId,
            UUID staffId,
            Instant startAt,
            int durationMinutes,
            String customerName,
            String petName,
            String notes
    ) {
        TimeInterval interval = TimeInterval.ofDurationMinutes(startAt, durationMinutes);
        return new BookingEntity(
                UUID.randomUUID(),
                tenantId,
                serviceId,
                staffId,
                interval.start(),
                interval.end(),
                customerName,
                petName,
                notes
        );
    }
}
