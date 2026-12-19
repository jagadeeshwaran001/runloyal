package com.runloyal.catalog.query;

import com.runloyal.catalog.domain.ResourceStatus;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.LinkedHashMap;
import java.util.Map;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StatusCounts {

    public static final String ALL = "ALL";

    /** Row counts for the "All" tab plus one per {@link ResourceStatus}, under the same base filter. */
    public static <E> Map<String, Long> of(JpaSpecificationExecutor<E> repository, Specification<E> baseFilter) {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put(ALL, repository.count(baseFilter));
        for (ResourceStatus status : ResourceStatus.values()) {
            counts.put(status.name(), repository.count(baseFilter.and(CatalogSpecifications.hasStatus(status))));
        }
        return counts;
    }
}
