package com.runloyal.catalog.web.dto;

import com.runloyal.catalog.domain.ResourceStatus;
import com.runloyal.catalog.query.ServiceSortField;
import com.runloyal.common.pagination.SortDirection;

import java.util.UUID;

/** Query parameters for {@code GET /api/services/search}. */
public record ServiceSearchRequest(
        String search,
        ResourceStatus status,
        String category,
        UUID staffId,
        ServiceSortField sort,
        SortDirection direction,
        String cursor,
        Integer limit
) {
    public ServiceSearchRequest {
        sort = sort == null ? ServiceSortField.NAME : sort;
        direction = direction == null ? SortDirection.ASC : direction;
        category = category == null || category.isBlank() ? null : category.trim();
    }
}
