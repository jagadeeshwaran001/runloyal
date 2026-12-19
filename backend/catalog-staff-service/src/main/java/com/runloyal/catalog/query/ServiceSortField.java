package com.runloyal.catalog.query;

import com.runloyal.catalog.domain.ResourceStatus;
import com.runloyal.catalog.domain.ServiceEntity;
import com.runloyal.common.pagination.SortExpressions;
import com.runloyal.common.pagination.SortField;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.function.BiFunction;
import java.util.function.Function;

@Getter
@RequiredArgsConstructor
public enum ServiceSortField implements SortField<ServiceEntity> {
    NAME(SortExpressions.text("name"), e -> SortExpressions.normalizeText(e.getName()), raw -> raw),
    CATEGORY(SortExpressions.text("category"), e -> SortExpressions.normalizeText(e.getCategory()), raw -> raw),
    DURATION(SortExpressions.attribute("durationMinutes"), ServiceEntity::getDurationMinutes, Integer::valueOf),
    PRICE(SortExpressions.attribute("price"), ServiceEntity::getPrice, BigDecimal::new),
    STATUS(SortExpressions.attribute("status"), ServiceEntity::getStatus, ResourceStatus::valueOf),
    CREATED_AT(SortExpressions.attribute("createdAt"), ServiceEntity::getCreatedAt, Instant::parse);

    private final BiFunction<Root<ServiceEntity>, CriteriaBuilder, Expression<? extends Comparable<?>>> expression;
    private final Function<ServiceEntity, ? extends Comparable<?>> extractor;
    private final Function<String, ? extends Comparable<?>> parser;
}
