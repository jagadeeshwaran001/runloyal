package com.runloyal.catalog.web.dto;

import java.util.List;
import java.util.UUID;

/** Ids of services and staff whose name contains a search term; lets booking-service search by those names. */
public record CatalogNameMatchesResponse(
        List<UUID> serviceIds,
        List<UUID> staffIds
) {}
