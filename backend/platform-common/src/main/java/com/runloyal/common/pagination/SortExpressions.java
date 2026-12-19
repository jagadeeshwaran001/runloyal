package com.runloyal.common.pagination;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Locale;
import java.util.function.BiFunction;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SortExpressions {

    public static <E> BiFunction<Root<E>, CriteriaBuilder, Expression<? extends Comparable<?>>> attribute(String name) {
        return (root, cb) -> root.<Comparable<Object>>get(name);
    }

    /** Case-insensitive, null-safe text ordering; pair with {@link #normalizeText(String)} as the extractor. */
    public static <E> BiFunction<Root<E>, CriteriaBuilder, Expression<? extends Comparable<?>>> text(String name) {
        return (root, cb) -> cb.lower(cb.coalesce(root.<String>get(name), ""));
    }

    public static String normalizeText(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
