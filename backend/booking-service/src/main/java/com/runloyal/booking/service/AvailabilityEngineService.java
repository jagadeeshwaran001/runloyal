package com.runloyal.booking.service;

import com.runloyal.booking.domain.BookingStatus;
import com.runloyal.booking.port.CatalogQueryPort;
import com.runloyal.booking.repository.BookingRepository;
import com.runloyal.booking.rule.AvailabilityEvaluationContext;
import com.runloyal.booking.rule.AvailabilityRule;
import com.runloyal.booking.rule.RuleResult;
import com.runloyal.booking.web.dto.AvailableStaffResponse;
import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.common.time.TimeInterval;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Multithreaded Availability Engine:
 * - Evaluates all assigned staff candidates concurrently on the bounded availabilityComputeExecutor
 *   with ContextPropagatingTaskDecorator preserving TenantContext & MDC.
 * - Open/Closed via Spring-injected List&lt;AvailabilityRule&gt;.
 */
@Service
public class AvailabilityEngineService {

    private final CatalogQueryPort catalogQueryPort;
    private final BookingRepository bookingRepository;
    private final List<AvailabilityRule> rules;
    private final ThreadPoolTaskExecutor computeExecutor;
    private final Clock clock;

    public AvailabilityEngineService(
            CatalogQueryPort catalogQueryPort,
            BookingRepository bookingRepository,
            List<AvailabilityRule> rules,
            @Qualifier("availabilityComputeExecutor") ThreadPoolTaskExecutor computeExecutor,
            Clock clock) {
        this.catalogQueryPort = catalogQueryPort;
        this.bookingRepository = bookingRepository;
        this.rules = rules;
        this.computeExecutor = computeExecutor;
        this.clock = clock;
    }

    /** Not transactional: the single booking query runs in the repository's own read-only transaction. */
    public List<AvailableStaffResponse> findEligibleStaff(TenantPrincipal principal, UUID serviceId, Instant startAt) {
        if (!startAt.isAfter(clock.instant())) {
            return List.of();
        }
        CatalogQueryPort.CatalogAvailabilityContext catalog = catalogQueryPort.getAvailabilityContext(
                principal.tenantId(), serviceId, startAt.atZone(principal.timezone()).toLocalDate());

        if (!"ACTIVE".equalsIgnoreCase(catalog.serviceStatus()) || catalog.assignedStaff().isEmpty()) {
            return List.of();
        }

        TimeInterval candidateSlot = TimeInterval.ofDurationMinutes(startAt, catalog.durationMinutes());
        List<UUID> staffIds = catalog.assignedStaff().stream()
                .map(CatalogQueryPort.StaffCandidate::staffId)
                .toList();

        Map<UUID, List<TimeInterval>> bookedByStaff = bookingRepository
                .findOverlappingBookings(principal.tenantId(), staffIds, BookingStatus.CONFIRMED,
                        candidateSlot.start(), candidateSlot.end())
                .stream()
                .collect(Collectors.groupingBy(
                        b -> b.getStaffId(),
                        Collectors.mapping(b -> new TimeInterval(b.getStartAt(), b.getEndAt()), Collectors.toList())
                ));

        List<CompletableFuture<CatalogQueryPort.StaffCandidate>> futures = catalog.assignedStaff().stream()
                .map(staff -> CompletableFuture.supplyAsync(() -> {
                    AvailabilityEvaluationContext evalCtx = new AvailabilityEvaluationContext(
                            catalog,
                            staff,
                            candidateSlot,
                            principal.timezone(),
                            bookedByStaff.getOrDefault(staff.staffId(), List.of())
                    );
                    return evaluateAllRules(evalCtx).eligible() ? staff : null;
                }, computeExecutor).orTimeout(5, TimeUnit.SECONDS))
                .toList();

        return futures.stream()
                .map(CompletableFuture::join)
                .filter(staff -> staff != null)
                .map(staff -> new AvailableStaffResponse(
                        staff.staffId(), principal.tenantId(), staff.name(), staff.email(), staff.status()))
                .toList();
    }

    public RuleResult evaluateAllRules(AvailabilityEvaluationContext ctx) {
        for (AvailabilityRule rule : rules) {
            RuleResult result = rule.evaluate(ctx);
            if (!result.eligible()) {
                return result;
            }
        }
        return RuleResult.ok();
    }
}
