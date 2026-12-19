package com.runloyal.common.pagination;

import com.runloyal.common.exception.ValidationException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keyset (seek) pagination over JPA entities with a UUID {@code id} attribute.
 * Rows are ordered by (sort expression, id) so the ordering is total and stable across pages,
 * and each page is fetched with {@code WHERE (sort, id) > (lastSort, lastId)} instead of OFFSET.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class KeysetPaginator {

    private static final String ID_ATTRIBUTE = "id";

    public static <E> CursorPage<E> fetch(
            EntityManager entityManager,
            Class<E> entityType,
            Specification<E> filter,
            KeysetPageRequest<E> page
    ) {
        SortField<E> sort = page.sort();
        SortDirection direction = page.direction();
        CursorCodec.Position position = CursorCodec.decode(page.cursor(), sort.name(), direction);

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<E> query = cb.createQuery(entityType);
        Root<E> root = query.from(entityType);
        Expression<? extends Comparable<?>> sortExpression = sort.getExpression().apply(root, cb);
        Path<UUID> idPath = root.get(ID_ATTRIBUTE);

        List<Predicate> predicates = new ArrayList<>();
        if (filter != null) {
            Predicate filterPredicate = filter.toPredicate(root, query, cb);
            if (filterPredicate != null) {
                predicates.add(filterPredicate);
            }
        }
        if (position != null) {
            Comparable<?> lastValue;
            try {
                lastValue = sort.getParser().apply(position.value());
            } catch (RuntimeException ex) {
                throw new ValidationException("Malformed pagination cursor");
            }
            predicates.add(seekPredicate(cb, sortExpression, lastValue, idPath, position.id(), direction));
        }

        query.select(root)
                .where(predicates.toArray(Predicate[]::new))
                .orderBy(order(cb, sortExpression, direction), order(cb, idPath, direction));

        List<E> rows = entityManager.createQuery(query)
                .setMaxResults(page.limit() + 1)
                .getResultList();

        boolean hasMore = rows.size() > page.limit();
        List<E> items = hasMore ? List.copyOf(rows.subList(0, page.limit())) : List.copyOf(rows);
        String nextCursor = null;
        if (hasMore) {
            E last = items.get(items.size() - 1);
            UUID lastId = (UUID) entityManager.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(last);
            nextCursor = CursorCodec.encode(sort.name(), direction, lastId,
                    String.valueOf(sort.getExtractor().apply(last)));
        }
        return new CursorPage<>(items, nextCursor, hasMore, Map.of());
    }

    private static Order order(CriteriaBuilder cb, Expression<?> expression, SortDirection direction) {
        return direction.isAscending() ? cb.asc(expression) : cb.desc(expression);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate seekPredicate(
            CriteriaBuilder cb,
            Expression sortExpression,
            Comparable lastValue,
            Path<UUID> idPath,
            UUID lastId,
            SortDirection direction
    ) {
        Predicate beyondValue = direction.isAscending()
                ? cb.greaterThan(sortExpression, lastValue)
                : cb.lessThan(sortExpression, lastValue);
        Predicate beyondId = direction.isAscending()
                ? cb.greaterThan(idPath, lastId)
                : cb.lessThan(idPath, lastId);
        return cb.or(beyondValue, cb.and(cb.equal(sortExpression, lastValue), beyondId));
    }
}
