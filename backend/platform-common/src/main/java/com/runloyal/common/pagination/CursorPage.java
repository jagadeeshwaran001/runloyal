package com.runloyal.common.pagination;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * One page of a keyset-paginated listing.
 *
 * @param nextCursor opaque token to request the following page; {@code null} when {@code hasMore} is false
 * @param counts     optional facet counts (e.g. per status tab) computed with the same search filters
 */
public record CursorPage<T>(
        List<T> items,
        String nextCursor,
        boolean hasMore,
        Map<String, Long> counts
) {
    public <R> CursorPage<R> map(Function<List<T>, List<R>> mapper) {
        return new CursorPage<>(mapper.apply(items), nextCursor, hasMore, counts);
    }

    public CursorPage<T> withCounts(Map<String, Long> facetCounts) {
        return new CursorPage<>(items, nextCursor, hasMore, facetCounts);
    }
}
