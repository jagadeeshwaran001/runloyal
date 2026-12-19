package com.runloyal.booking.query;

import com.runloyal.booking.domain.BookingEntity;
import com.runloyal.booking.domain.BookingStatus;
import com.runloyal.booking.port.CatalogQueryPort.CatalogNameMatches;
import com.runloyal.common.pagination.SearchPatterns;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BookingSpecifications {

    /** Booking codes are rendered as "BK-" + the first 8 hex characters of the id. */
    private static final String BOOKING_CODE_PREFIX = "bk-";
    private static final int BOOKING_CODE_LENGTH = 8;
    private static final Pattern HEX = Pattern.compile("[0-9a-f]{1,8}");

    public static Specification<BookingEntity> belongsToTenant(UUID tenantId) {
        return (root, query, cb) -> cb.equal(root.get("tenantId"), tenantId);
    }

    /** Bookings overlapping [from, to); either bound may be omitted. */
    public static Specification<BookingEntity> overlaps(Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (to != null) {
                predicates.add(cb.lessThan(root.<Instant>get("startAt"), to));
            }
            if (from != null) {
                predicates.add(cb.greaterThan(root.<Instant>get("endAt"), from));
            }
            return predicates.isEmpty() ? null : cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<BookingEntity> forService(UUID serviceId) {
        return (root, query, cb) -> serviceId == null ? null : cb.equal(root.get("serviceId"), serviceId);
    }

    public static Specification<BookingEntity> forStaff(UUID staffId) {
        return (root, query, cb) -> staffId == null ? null : cb.equal(root.get("staffId"), staffId);
    }

    public static Specification<BookingEntity> inView(BookingView view, Instant now) {
        return (root, query, cb) -> {
            if (view == null) {
                return null;
            }
            return switch (view) {
                case CANCELLED -> cb.equal(root.get("status"), BookingStatus.CANCELLED);
                case UPCOMING -> cb.and(
                        cb.equal(root.get("status"), BookingStatus.CONFIRMED),
                        cb.greaterThanOrEqualTo(root.<Instant>get("endAt"), now));
                case COMPLETED -> cb.and(
                        cb.equal(root.get("status"), BookingStatus.CONFIRMED),
                        cb.lessThan(root.<Instant>get("endAt"), now));
            };
        };
    }

    /**
     * Matches on customer name, pet name, booking code, or (via ids resolved by catalog-staff-service)
     * service and staff names.
     */
    public static Specification<BookingEntity> matches(String normalizedTerm, CatalogNameMatches nameMatches) {
        return (root, query, cb) -> {
            if (normalizedTerm == null) {
                return null;
            }
            String pattern = SearchPatterns.contains(normalizedTerm);
            List<Predicate> anyOf = new ArrayList<>();
            anyOf.add(cb.like(cb.lower(root.get("customerName")), pattern, SearchPatterns.ESCAPE));
            anyOf.add(cb.like(cb.lower(cb.coalesce(root.<String>get("petName"), "")), pattern, SearchPatterns.ESCAPE));

            String code = normalizedTerm.startsWith(BOOKING_CODE_PREFIX)
                    ? normalizedTerm.substring(BOOKING_CODE_PREFIX.length())
                    : normalizedTerm;
            if (HEX.matcher(code).matches()) {
                anyOf.add(cb.like(
                        cb.substring(cb.lower(root.get("id").as(String.class)), 1, BOOKING_CODE_LENGTH),
                        "%" + code + "%"));
            }
            if (nameMatches != null && !nameMatches.serviceIds().isEmpty()) {
                anyOf.add(root.get("serviceId").in(nameMatches.serviceIds()));
            }
            if (nameMatches != null && !nameMatches.staffIds().isEmpty()) {
                anyOf.add(root.get("staffId").in(nameMatches.staffIds()));
            }
            return cb.or(anyOf.toArray(Predicate[]::new));
        };
    }
}
