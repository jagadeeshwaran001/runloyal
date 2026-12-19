package com.runloyal.booking.query;

import com.runloyal.booking.domain.BookingEntity;
import com.runloyal.booking.domain.BookingStatus;
import com.runloyal.common.pagination.SortExpressions;
import com.runloyal.common.pagination.SortField;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.Instant;
import java.util.function.BiFunction;
import java.util.function.Function;

@Getter
@RequiredArgsConstructor
public enum BookingSortField implements SortField<BookingEntity> {
    START_AT(SortExpressions.attribute("startAt"), BookingEntity::getStartAt, Instant::parse),
    CUSTOMER_NAME(SortExpressions.text("customerName"), e -> SortExpressions.normalizeText(e.getCustomerName()), raw -> raw),
    PET_NAME(SortExpressions.text("petName"), e -> SortExpressions.normalizeText(e.getPetName()), raw -> raw),
    STATUS(SortExpressions.attribute("status"), BookingEntity::getStatus, BookingStatus::valueOf),
    CREATED_AT(SortExpressions.attribute("createdAt"), BookingEntity::getCreatedAt, Instant::parse);

    private final BiFunction<Root<BookingEntity>, CriteriaBuilder, Expression<? extends Comparable<?>>> expression;
    private final Function<BookingEntity, ? extends Comparable<?>> extractor;
    private final Function<String, ? extends Comparable<?>> parser;
}
