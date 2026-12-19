package com.runloyal.common.pagination;

import com.runloyal.common.exception.ValidationException;

import java.util.Objects;

public record KeysetPageRequest<E>(
        SortField<E> sort,
        SortDirection direction,
        String cursor,
        int limit
) {
    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    public KeysetPageRequest {
        Objects.requireNonNull(sort, "sort must not be null");
        Objects.requireNonNull(direction, "direction must not be null");
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new ValidationException("limit must be between 1 and " + MAX_LIMIT);
        }
    }

    public static <E> KeysetPageRequest<E> of(
            SortField<E> sort, SortDirection direction, String cursor, Integer limit
    ) {
        return new KeysetPageRequest<>(sort, direction, cursor, limit == null ? DEFAULT_LIMIT : limit);
    }
}
