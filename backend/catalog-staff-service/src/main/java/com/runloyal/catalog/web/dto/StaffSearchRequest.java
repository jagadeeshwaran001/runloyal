package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.ResourceStatus;
import com.runloyal.catalog.query.StaffSortField;
import com.runloyal.common.pagination.SortDirection;

/** Query parameters for {@code GET /api/staff/search}. */
public record StaffSearchRequest(
        String search,
        ResourceStatus status,
        StaffSortField sort,
        SortDirection direction,
        String cursor,
        Integer limit
) {
    public StaffSearchRequest {
        sort = sort == null ? StaffSortField.NAME : sort;
        direction = direction == null ? SortDirection.ASC : direction;
    }
}
