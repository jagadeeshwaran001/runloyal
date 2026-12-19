package com.runloyal.booking.port;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Strategy port for serializing concurrent booking attempts. Locks are held until the
 * surrounding transaction completes, so a waiter always observes the holder's committed writes.
 */
public interface BookingLockPort {
    <T> T executeWithStaffLock(UUID tenantId, UUID staffId, Supplier<T> action);

    <T> T executeWithIdempotencyLock(UUID tenantId, String idempotencyKey, Supplier<T> action);
}
