package com.runloyal.booking.repository;

import com.runloyal.booking.domain.IdempotencyRecordEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRecordRepository
        extends JpaRepository<IdempotencyRecordEntity, IdempotencyRecordEntity.IdempotencyId> {
}
