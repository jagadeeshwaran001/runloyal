package com.runloyal.booking.adapter;

import com.runloyal.booking.port.BookingLockPort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Strategy implementation for booking serialization:
 * - In production (PostgreSQL): transaction-scoped pg_advisory_xact_lock(hashtext(key)).
 * - In in-memory test mode (H2): a fair ReentrantLock stripe per key, released only after the
 *   surrounding transaction commits or rolls back (matching advisory-xact-lock semantics).
 */
@Component
public class StaffBookingLockStrategy implements BookingLockPort {

    @PersistenceContext
    private EntityManager entityManager;

    private final String lockMode;
    private final ConcurrentHashMap<String, ReentrantLock> localStripes = new ConcurrentHashMap<>();

    public StaffBookingLockStrategy(@Value("${app.locking.mode:postgres}") String lockMode) {
        this.lockMode = lockMode;
    }

    @Override
    public <T> T executeWithStaffLock(UUID tenantId, UUID staffId, Supplier<T> action) {
        return executeWithLock("staff:" + tenantId + ":" + staffId, action);
    }

    @Override
    public <T> T executeWithIdempotencyLock(UUID tenantId, String idempotencyKey, Supplier<T> action) {
        return executeWithLock("idem:" + tenantId + ":" + idempotencyKey, action);
    }

    private <T> T executeWithLock(String lockKey, Supplier<T> action) {
        if ("postgres".equalsIgnoreCase(lockMode)) {
            entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(:key))")
                    .setParameter("key", lockKey)
                    .getSingleResult();
            return action.get();
        }

        ReentrantLock lock = localStripes.computeIfAbsent(lockKey, k -> new ReentrantLock(true));
        lock.lock();
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            try {
                return action.get();
            } finally {
                lock.unlock();
            }
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                lock.unlock();
            }
        });
        return action.get();
    }
}
