package com.runloyal.booking.web.dto;

import com.runloyal.booking.query.BookingSortField;
import com.runloyal.booking.query.BookingView;
import com.runloyal.common.pagination.SortDirection;

import java.time.Instant;
import java.util.UUID;

/** Query parameters for {@code GET /api/bookings/search}. */
public record BookingSearchRequest(
        String search,
        BookingView status,
        UUID serviceId,
        UUID staffId,
        Instant from,
        Instant to,
        BookingSortField sort,
        SortDirection direction,
        String cursor,
        Integer limit
) {
    public BookingSearchRequest {
        sort = sort == null ? BookingSortField.START_AT : sort;
        direction = direction == null ? SortDirection.DESC : direction;
    }
}
