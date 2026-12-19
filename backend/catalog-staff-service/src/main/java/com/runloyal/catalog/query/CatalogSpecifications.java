package com.runloyal.catalog.query;

import com.runloyal.catalog.domain.ResourceStatus;
import com.runloyal.catalog.domain.ServiceEntity;
import com.runloyal.catalog.domain.ServiceStaffEntity;
import com.runloyal.catalog.domain.StaffEntity;
import com.runloyal.common.pagination.SearchPatterns;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.Locale;
import java.util.UUID;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CatalogSpecifications {

    public static <E> Specification<E> belongsToTenant(UUID tenantId) {
        return (root, query, cb) -> cb.equal(root.get("tenantId"), tenantId);
    }

    public static <E> Specification<E> hasStatus(ResourceStatus status) {
        return (root, query, cb) -> status == null ? null : cb.equal(root.get("status"), status);
    }

    /** Matches services whose name or category contains the (already normalized) term. */
    public static Specification<ServiceEntity> serviceMatches(String normalizedTerm) {
        return (root, query, cb) -> {
            if (normalizedTerm == null) {
                return null;
            }
            String pattern = SearchPatterns.contains(normalizedTerm);
            return cb.or(
                    cb.like(cb.lower(root.get("name")), pattern, SearchPatterns.ESCAPE),
                    cb.like(cb.lower(root.get("category")), pattern, SearchPatterns.ESCAPE)
            );
        };
    }

    /** Case-insensitive exact match on category. */
    public static Specification<ServiceEntity> hasCategory(String category) {
        return (root, query, cb) -> category == null
                ? null
                : cb.equal(cb.lower(root.get("category")), category.toLowerCase(Locale.ROOT));
    }

    /** Services the given staff member is assigned to (tenant-scoped). */
    public static Specification<ServiceEntity> assignedToStaff(UUID tenantId, UUID staffId) {
        return (root, query, cb) -> {
            if (staffId == null) {
                return null;
            }
            Subquery<UUID> assigned = query.subquery(UUID.class);
            Root<ServiceStaffEntity> link = assigned.from(ServiceStaffEntity.class);
            assigned.select(link.get("id").get("serviceId")).where(
                    cb.equal(link.get("tenantId"), tenantId),
                    cb.equal(link.get("id").get("staffId"), staffId)
            );
            return root.get("id").in(assigned);
        };
    }

    /** Matches staff whose name or email contains the (already normalized) term. */
    public static Specification<StaffEntity> staffMatches(String normalizedTerm) {
        return (root, query, cb) -> {
            if (normalizedTerm == null) {
                return null;
            }
            String pattern = SearchPatterns.contains(normalizedTerm);
            return cb.or(
                    cb.like(cb.lower(root.get("name")), pattern, SearchPatterns.ESCAPE),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("email"), "")), pattern, SearchPatterns.ESCAPE)
            );
        };
    }
}
