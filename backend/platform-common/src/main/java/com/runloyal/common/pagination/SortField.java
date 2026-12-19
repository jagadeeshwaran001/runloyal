package com.runloyal.common.pagination;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;

import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * A sortable column usable as a keyset (cursor) pagination key.
 * The expression must never evaluate to NULL, and {@link #getExtractor()} must return exactly the value
 * the expression yields for a loaded entity, otherwise cursors would skip or repeat rows.
 */
public interface SortField<E> {

    String name();

    BiFunction<Root<E>, CriteriaBuilder, Expression<? extends Comparable<?>>> getExpression();

    Function<E, ? extends Comparable<?>> getExtractor();

    Function<String, ? extends Comparable<?>> getParser();
}
