package com.indexer.common.domain;

import java.util.List;

/**
 * Generic cursor-based pagination wrapper.
 *
 * @param items      page of results
 * @param nextCursor opaque cursor to pass in the next request; null when no more pages
 * @param total      total matching count (may be approximate for very large sets)
 */
public record PagedResult<T>(List<T> items, String nextCursor, long total) {

    public static <T> PagedResult<T> of(List<T> items, String nextCursor, long total) {
        return new PagedResult<>(items, nextCursor, total);
    }

    public static <T> PagedResult<T> empty() {
        return new PagedResult<>(List.of(), null, 0L);
    }

    public boolean hasMore() {
        return nextCursor != null;
    }
}
