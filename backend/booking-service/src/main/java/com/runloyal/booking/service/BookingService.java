package com.runloyal.booking.service;

import com.runloyal.booking.domain.BookingEntity;
import com.runloyal.booking.domain.BookingFactory;
import com.runloyal.booking.domain.BookingStatus;
import com.runloyal.booking.domain.IdempotencyRecordEntity;
import com.runloyal.booking.domain.OutboxEventEntity;
import com.runloyal.booking.port.BookingLockPort;
import com.runloyal.booking.port.CatalogQueryPort;
import com.runloyal.booking.port.CatalogQueryPort.CatalogNameMatches;
import com.runloyal.booking.query.BookingSpecifications;
import com.runloyal.booking.query.BookingView;
import com.runloyal.booking.repository.BookingRepository;
import com.runloyal.booking.repository.IdempotencyRecordRepository;
import com.runloyal.booking.repository.OutboxEventRepository;
import com.runloyal.booking.rule.AvailabilityEvaluationContext;
import com.runloyal.booking.rule.RuleResult;
import com.runloyal.booking.web.dto.BookingResponse;
import com.runloyal.booking.web.dto.BookingSearchRequest;
import com.runloyal.booking.web.dto.CreateBookingRequest;
import com.runloyal.common.exception.ConflictException;
import com.runloyal.common.exception.ResourceNotFoundException;
import com.runloyal.common.exception.ValidationException;
import com.runloyal.common.pagination.CursorPage;
import com.runloyal.common.pagination.KeysetPageRequest;
import com.runloyal.common.pagination.KeysetPaginator;
import com.runloyal.common.pagination.SearchPatterns;
import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.common.time.TimeInterval;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingService {

    private static final String ALL_COUNT_KEY = "ALL";
    private static final Duration MAX_CALENDAR_RANGE = Duration.ofDays(62);
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    private final CatalogQueryPort catalogQueryPort;
    private final BookingLockPort bookingLockPort;
    private final AvailabilityEngineService availabilityEngine;
    private final BookingFactory bookingFactory;
    private final BookingRepository bookingRepository;
    private final IdempotencyRecordRepository idempotencyRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final EntityManager entityManager;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<BookingResponse> getCalendarBookings(
            UUID tenantId, Instant from, Instant to, UUID serviceId, UUID staffId
    ) {
        if (!from.isBefore(to)) {
            throw new ValidationException("'from' must be before 'to'");
        }
        if (Duration.between(from, to).compareTo(MAX_CALENDAR_RANGE) > 0) {
            throw new ValidationException("Calendar range must not exceed " + MAX_CALENDAR_RANGE.toDays() + " days");
        }
        return bookingRepository.findForCalendar(tenantId, from, to, serviceId, staffId).stream()
                .map(BookingResponse::from)
                .toList();
    }

    /** Not transactional itself: the remote catalog lookup must not hold a pooled DB connection. */
    public CursorPage<BookingResponse> searchBookings(UUID tenantId, BookingSearchRequest request) {
        String term = SearchPatterns.normalize(request.search());
        CatalogNameMatches nameMatches = term == null
                ? CatalogNameMatches.NONE
                : catalogQueryPort.findNameMatches(tenantId, term);
        return readOnlyTransaction().execute(status -> searchLocal(tenantId, request, term, nameMatches));
    }

    private CursorPage<BookingResponse> searchLocal(
            UUID tenantId, BookingSearchRequest request, String term, CatalogNameMatches nameMatches
    ) {
        Instant now = clock.instant();

        Specification<BookingEntity> baseFilter = Specification.allOf(
                BookingSpecifications.belongsToTenant(tenantId),
                BookingSpecifications.overlaps(request.from(), request.to()),
                BookingSpecifications.forService(request.serviceId()),
                BookingSpecifications.forStaff(request.staffId()),
                BookingSpecifications.matches(term, nameMatches)
        );
        CursorPage<BookingEntity> page = KeysetPaginator.fetch(
                entityManager,
                BookingEntity.class,
                baseFilter.and(BookingSpecifications.inView(request.status(), now)),
                KeysetPageRequest.of(request.sort(), request.direction(), request.cursor(), request.limit())
        );
        return page.map(bookings -> bookings.stream().map(BookingResponse::from).toList())
                .withCounts(viewCounts(baseFilter, now));
    }

    private Map<String, Long> viewCounts(Specification<BookingEntity> baseFilter, Instant now) {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put(ALL_COUNT_KEY, bookingRepository.count(baseFilter));
        for (BookingView view : BookingView.values()) {
            counts.put(view.name(), bookingRepository.count(baseFilter.and(BookingSpecifications.inView(view, now))));
        }
        return counts;
    }

    @Transactional(readOnly = true)
    public BookingResponse getBooking(UUID tenantId, UUID bookingId) {
        BookingEntity booking = bookingRepository.findByIdAndTenantId(bookingId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        return BookingResponse.from(booking);
    }

    /**
     * Not transactional itself: replay detection and the remote catalog lookup run before a DB
     * connection or advisory lock is taken; only {@link #persistBooking} runs inside a transaction.
     */
    public BookingResponse createBooking(
            TenantPrincipal principal, CreateBookingRequest request, String idempotencyKey
    ) {
        String key = idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey;
        if (key != null && key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new ValidationException("Idempotency-Key must be at most " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        UUID tenantId = principal.tenantId();
        if (key != null) {
            Optional<BookingResponse> replay = readOnlyTransaction()
                    .execute(status -> findIdempotentReplay(tenantId, key, request));
            if (replay != null && replay.isPresent()) {
                return replay.get();
            }
        }
        if (!request.startAt().isAfter(clock.instant())) {
            throw new ConflictException("SLOT_IN_PAST", "Bookings cannot start in the past");
        }

        CatalogQueryPort.CatalogAvailabilityContext catalog = catalogQueryPort.getAvailabilityContext(
                tenantId, request.serviceId(), request.startAt().atZone(principal.timezone()).toLocalDate());
        CatalogQueryPort.StaffCandidate staff = catalog.assignedStaff().stream()
                .filter(s -> s.staffId().equals(request.staffId()))
                .findFirst()
                .orElseThrow(() -> new ConflictException("STAFF_NOT_ASSIGNED",
                        "Selected staff member is not assigned to this service"));

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        try {
            return tx.execute(status -> key == null
                    ? persistBooking(principal, request, null, catalog, staff)
                    : bookingLockPort.executeWithIdempotencyLock(tenantId, key, () ->
                            findIdempotentReplay(tenantId, key, request)
                                    .orElseGet(() -> persistBooking(principal, request, key, catalog, staff))));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("BOOKING_CONFLICT", "Slot was concurrently booked by another request");
        }
    }

    private Optional<BookingResponse> findIdempotentReplay(UUID tenantId, String key, CreateBookingRequest request) {
        return idempotencyRepository.findById(new IdempotencyRecordEntity.IdempotencyId(tenantId, key))
                .map(record -> {
                    BookingResponse existing = getBooking(tenantId, record.getBookingId());
                    if (!existing.serviceId().equals(request.serviceId())
                            || !existing.staffId().equals(request.staffId())
                            || !existing.startAt().equals(request.startAt())) {
                        throw new ConflictException("IDEMPOTENCY_KEY_REUSED",
                                "Idempotency-Key was already used for a different booking request");
                    }
                    return existing;
                });
    }

    private BookingResponse persistBooking(
            TenantPrincipal principal,
            CreateBookingRequest request,
            String idempotencyKey,
            CatalogQueryPort.CatalogAvailabilityContext catalog,
            CatalogQueryPort.StaffCandidate staff
    ) {
        UUID tenantId = principal.tenantId();
        TimeInterval candidateSlot = TimeInterval.ofDurationMinutes(request.startAt(), catalog.durationMinutes());
        return bookingLockPort.executeWithStaffLock(tenantId, request.staffId(), () -> {
            List<TimeInterval> overlapping = bookingRepository.findOverlappingBookings(
                            tenantId, List.of(request.staffId()), BookingStatus.CONFIRMED,
                            candidateSlot.start(), candidateSlot.end())
                    .stream()
                    .map(b -> new TimeInterval(b.getStartAt(), b.getEndAt()))
                    .toList();

            AvailabilityEvaluationContext evalCtx = new AvailabilityEvaluationContext(
                    catalog, staff, candidateSlot, principal.timezone(), overlapping
            );
            RuleResult result = availabilityEngine.evaluateAllRules(evalCtx);
            if (!result.eligible()) {
                throw new ConflictException("SLOT_UNAVAILABLE", result.reason());
            }

            BookingEntity booking = bookingFactory.createConfirmed(
                    tenantId, request.serviceId(), request.staffId(),
                    request.startAt(), catalog.durationMinutes(),
                    request.customerName(), request.petName(), request.notes()
            );
            bookingRepository.saveAndFlush(booking);

            if (idempotencyKey != null && !idempotencyKey.isBlank()) {
                idempotencyRepository.save(new IdempotencyRecordEntity(tenantId, idempotencyKey, booking.getId()));
            }

            outboxEventRepository.save(new OutboxEventEntity(
                    tenantId, "BOOKING", booking.getId(), "BOOKING_CONFIRMED",
                    "{\"bookingId\":\"" + booking.getId() + "\",\"staffId\":\"" + booking.getStaffId() + "\"}"
            ));

            return BookingResponse.from(booking);
        });
    }

    private TransactionTemplate readOnlyTransaction() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setReadOnly(true);
        return tx;
    }

    @Transactional
    public BookingResponse cancelBooking(UUID tenantId, UUID bookingId) {
        BookingEntity booking = bookingRepository.findForUpdate(bookingId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        booking.cancel();
        bookingRepository.save(booking);
        outboxEventRepository.save(new OutboxEventEntity(
                tenantId, "BOOKING", bookingId, "BOOKING_CANCELLED",
                "{\"bookingId\":\"" + bookingId + "\"}"
        ));
        return BookingResponse.from(booking);
    }
}
