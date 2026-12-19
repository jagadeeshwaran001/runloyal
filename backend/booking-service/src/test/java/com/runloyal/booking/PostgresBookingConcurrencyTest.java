package com.runloyal.booking;

import com.runloyal.booking.port.CatalogQueryPort;
import com.runloyal.booking.repository.BookingRepository;
import com.runloyal.booking.service.BookingService;
import com.runloyal.booking.web.dto.CreateBookingRequest;
import com.runloyal.common.exception.ConflictException;
import com.runloyal.common.security.TenantIdentityPort;
import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.common.security.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Exercises the production locking path (pg_advisory_xact_lock) and the GIST exclusion
 * constraint against a real PostgreSQL 16 instance. Skipped when Docker is unavailable.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class PostgresBookingConcurrencyTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.locations", () -> "classpath:db/migration/common,classpath:db/migration/postgres");
        registry.add("app.locking.mode", () -> "postgres");
    }

    private static final UUID TENANT_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SERVICE_GROOMING = UUID.fromString("11111111-1000-0000-0000-000000000001");
    private static final UUID STAFF_ALICE = UUID.fromString("11111111-2000-0000-0000-000000000001");

    @Autowired
    private BookingService bookingService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private TenantIdentityPort tenantIdentityPort;

    @MockitoBean
    private CatalogQueryPort catalogQueryPort;

    private TenantPrincipal principal;

    @BeforeEach
    void setUp() {
        principal = new TenantPrincipal(UUID.randomUUID(), TENANT_A, "Happy Paws", "okta|happypaws-admin",
                "admin@happypaws.test", "Admin", UserRole.TENANT_ADMIN, ZoneId.of("America/New_York"));
        var alice = new CatalogQueryPort.StaffCandidate(STAFF_ALICE, "Alice Morgan", "alice@happypaws.test", "ACTIVE",
                List.of(new CatalogQueryPort.AvailabilityWindow((short) 1, LocalTime.of(9, 0), LocalTime.of(18, 0), "WORKING")));
        when(catalogQueryPort.getAvailabilityContext(eq(TENANT_A), eq(SERVICE_GROOMING), any(java.time.LocalDate.class)))
                .thenReturn(new CatalogQueryPort.CatalogAvailabilityContext(
                        SERVICE_GROOMING, "Full Grooming", 90, "ACTIVE", List.of(alice)));
    }

    @Test
    void advisoryLockAllowsExactlyOneOfManyConcurrentBookings() throws Exception {
        // Monday 2030-01-07 09:00 EST; the 30-minute offsets all overlap the 90-minute first slot
        Instant base = Instant.parse("2030-01-07T14:00:00Z");
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        runConcurrently(12, idx -> () -> {
            try {
                bookingService.createBooking(principal, new CreateBookingRequest(SERVICE_GROOMING, STAFF_ALICE,
                        base.plusSeconds(1800L * (idx % 3)), "Customer " + idx, null, null), null);
                successes.incrementAndGet();
            } catch (ConflictException ex) {
                conflicts.incrementAndGet();
            }
            return null;
        });

        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(11);
    }

    @Test
    void concurrentIdempotentRetriesReturnTheSameBooking() throws Exception {
        CreateBookingRequest request = new CreateBookingRequest(SERVICE_GROOMING, STAFF_ALICE,
                Instant.parse("2030-01-14T14:00:00Z"), "Retry Rita", null, null);
        String key = "pg-retry-" + UUID.randomUUID();
        List<UUID> ids = runConcurrently(8, idx -> () -> bookingService.createBooking(principal, request, key).id());

        assertThat(ids).containsOnly(ids.get(0));
        assertThat(bookingRepository.findByIdAndTenantId(ids.get(0), TENANT_A)).isPresent();
    }

    @Test
    void exclusionConstraintRejectsOverlapEvenWhenApplicationChecksAreBypassed() {
        Instant start = Instant.parse("2030-01-21T15:00:00Z");
        insertConfirmed(start, start.plusSeconds(5400));
        assertThatThrownBy(() -> insertConfirmed(start.plusSeconds(1800), start.plusSeconds(7200)))
                .isInstanceOf(DataIntegrityViolationException.class);
        // Back-to-back (half-open interval) is allowed
        insertConfirmed(start.plusSeconds(5400), start.plusSeconds(7200));
    }

    private void insertConfirmed(Instant start, Instant end) {
        jdbcTemplate.update("""
                INSERT INTO bookings (id, tenant_id, service_id, staff_id, start_at, end_at, customer_name, status)
                VALUES (?, ?, ?, ?, ?, ?, 'Direct SQL', 'CONFIRMED')
                """, UUID.randomUUID(), TENANT_A, SERVICE_GROOMING, STAFF_ALICE,
                Timestamp.from(start), Timestamp.from(end));
    }

    private interface IndexedTask<T> {
        Callable<T> forIndex(int idx);
    }

    private static <T> List<T> runConcurrently(int threads, IndexedTask<T> task) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<T> callable = task.forIndex(i);
                futures.add(pool.submit(() -> {
                    barrier.await();
                    return callable.call();
                }));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get());
            }
            return results;
        } finally {
            pool.shutdown();
        }
    }
}
