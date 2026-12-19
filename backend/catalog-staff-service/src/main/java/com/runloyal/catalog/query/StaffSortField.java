package com.runloyal.catalog.query;

import com.runloyal.catalog.domain.ResourceStatus;
import com.runloyal.catalog.domain.StaffEntity;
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
public enum StaffSortField implements SortField<StaffEntity> {
    NAME(SortExpressions.text("name"), e -> SortExpressions.normalizeText(e.getName()), raw -> raw),
    EMAIL(SortExpressions.text("email"), e -> SortExpressions.normalizeText(e.getEmail()), raw -> raw),
    STATUS(SortExpressions.attribute("status"), StaffEntity::getStatus, ResourceStatus::valueOf),
    CREATED_AT(SortExpressions.attribute("createdAt"), StaffEntity::getCreatedAt, Instant::parse);

    private final BiFunction<Root<StaffEntity>, CriteriaBuilder, Expression<? extends Comparable<?>>> expression;
    private final Function<StaffEntity, ? extends Comparable<?>> extractor;
    private final Function<String, ? extends Comparable<?>> parser;
}
