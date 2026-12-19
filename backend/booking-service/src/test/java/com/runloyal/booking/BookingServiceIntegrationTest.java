package com.runloyal.booking;

import com.jayway.jsonpath.JsonPath;
import com.runloyal.booking.port.CatalogQueryPort;
import com.runloyal.booking.service.BookingService;
import com.runloyal.booking.web.dto.CreateBookingRequest;
import com.runloyal.common.exception.ConflictException;
import com.runloyal.common.security.TenantIdentityPort;
import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.common.security.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(BookingServiceIntegrationTest.FixedClockConfig.class)
class BookingServiceIntegrationTest {

    static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    private static final UUID TENANT_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SERVICE_GROOMING = UUID.fromString("11111111-1000-0000-0000-000000000001");
    private static final UUID STAFF_ALICE = UUID.fromString("11111111-2000-0000-0000-000000000001");
    private static final UUID STAFF_INACTIVE = UUID.fromString("11111111-2000-0000-0000-000000000099");
    private static final UUID TENANT_B_BOOKING = UUID.fromString("22222222-4000-0000-0000-000000000001");
    private static final UUID TENANT_A_BOOKING = UUID.fromString("11111111-4000-0000-0000-000000000001");

    private TenantPrincipal tenantAPrincipal;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingService bookingService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private TenantIdentityPort tenantIdentityPort;

    @MockitoBean
    private CatalogQueryPort catalogQueryPort;

    @BeforeEach
    void setUp() {
        tenantAPrincipal = new TenantPrincipal(
                UUID.randomUUID(), TENANT_A, "Happy Paws", "okta|happypaws-admin",
                "admin@happypaws.test", "Admin", UserRole.TENANT_ADMIN, ZoneId.of("America/New_York"));

        when(tenantIdentityPort.resolveByOktaSubject("okta|happypaws-admin"))
                .thenReturn(Optional.of(tenantAPrincipal));
        when(tenantIdentityPort.resolveByOktaSubject("okta|happypaws-staff"))
                .thenReturn(Optional.of(new TenantPrincipal(
                        UUID.randomUUID(), TENANT_A, "Happy Paws", "okta|happypaws-staff",
                        "staff@happypaws.test", "Staff", UserRole.STAFF, ZoneId.of("America/New_York"))));

        // Monday (dayOfWeek=1): Alice works 09:00-18:00 EST, Break 13:00-14:00 EST
        // Note: Seeded booking for Alice is 2026-12-21T15:30:00Z..17:00:00Z (= 10:30-12:00 EST)
        var alice = new CatalogQueryPort.StaffCandidate(
                STAFF_ALICE, "Alice Morgan", "alice@happypaws.test", "ACTIVE",
                List.of(
                        new CatalogQueryPort.AvailabilityWindow((short) 1, LocalTime.of(9, 0), LocalTime.of(18, 0), "WORKING"),
                        new CatalogQueryPort.AvailabilityWindow((short) 1, LocalTime.of(13, 0), LocalTime.of(14, 0), "BREAK")
                ));
        var inactiveStaff = new CatalogQueryPort.StaffCandidate(
                STAFF_INACTIVE, "Inactive Sam", "sam@happypaws.test", "INACTIVE",
                List.of(new CatalogQueryPort.AvailabilityWindow((short) 1, LocalTime.of(9, 0), LocalTime.of(18, 0), "WORKING")));

        var context = new CatalogQueryPort.CatalogAvailabilityContext(
                SERVICE_GROOMING, "Full Grooming", 90, "ACTIVE", List.of(alice, inactiveStaff));

        when(catalogQueryPort.getAvailabilityContext(eq(TENANT_A), eq(SERVICE_GROOMING), any(java.time.LocalDate.class)))
                .thenReturn(context);
    }

    @Test
    void tenantACannotReadTenantBBooking() throws Exception {
        mockMvc.perform(get("/api/bookings/" + TENANT_B_BOOKING)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void returnsEligibleStaffForValidSlotAndExcludesInactiveStaff() throws Exception {
        // 09:00-10:30 EST (14:00-15:30Z) touches seeded booking at 10:30 EST -> ALLOWED!
        mockMvc.perform(get("/api/services/" + SERVICE_GROOMING + "/available-staff")
                        .param("startAt", "2026-12-21T14:00:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(STAFF_ALICE.toString()));
    }

    @Test
    void excludesStaffWhenSlotOverlapsExistingBooking() throws Exception {
        // 11:00-12:30 EST (16:00-17:30Z) overlaps seeded booking 10:30-12:00 EST
        mockMvc.perform(get("/api/services/" + SERVICE_GROOMING + "/available-staff")
                        .param("startAt", "2026-12-21T16:00:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void excludesStaffWhenSlotCrossesBreak() throws Exception {
        // 12:30-14:00 EST (17:30-19:00Z) crosses break 13:00-14:00 EST
        mockMvc.perform(get("/api/services/" + SERVICE_GROOMING + "/available-staff")
                        .param("startAt", "2026-12-21T17:30:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void excludesStaffWhenSlotExceedsWorkingHours() throws Exception {
        // 17:00-18:30 EST (22:00-23:30Z) exceeds 18:00 EST working end
        mockMvc.perform(get("/api/services/" + SERVICE_GROOMING + "/available-staff")
                        .param("startAt", "2026-12-21T22:00:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void createAndCancelBookingFreesSlotAgain() throws Exception {
        // 14:00-15:30 EST (19:00-20:30Z)
        String body = """
                {
                  "serviceId": "%s",
                  "staffId": "%s",
                  "startAt": "2026-12-21T19:00:00Z",
                  "customerName": "John Doe",
                  "petName": "Rocky"
                }
                """.formatted(SERVICE_GROOMING, STAFF_ALICE);

        String response = mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andReturn().getResponse().getContentAsString();

        String bookingId = response.split("\"id\":\"")[1].split("\"")[0];

        // Slot is now blocked
        mockMvc.perform(get("/api/services/" + SERVICE_GROOMING + "/available-staff")
                        .param("startAt", "2026-12-21T19:00:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Cancel booking
        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Slot is available again
        mockMvc.perform(get("/api/services/" + SERVICE_GROOMING + "/available-staff")
                        .param("startAt", "2026-12-21T19:00:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void searchBookingsMatchesCustomerAndAppliesStatusViewOnServer() throws Exception {
        mockMvc.perform(get("/api/bookings/search")
                        .param("search", "sarah")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(TENANT_A_BOOKING.toString()))
                .andExpect(jsonPath("$.counts.ALL").value(1))
                .andExpect(jsonPath("$.counts.CANCELLED").value(0));

        mockMvc.perform(get("/api/bookings/search")
                        .param("search", "sarah")
                        .param("status", "CANCELLED")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.counts.ALL").value(1));

        // Tenant B's customer must never leak into tenant A's search
        mockMvc.perform(get("/api/bookings/search")
                        .param("search", "mike")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void searchBookingsMatchesBookingCodeAndCatalogNames() throws Exception {
        mockMvc.perform(get("/api/bookings/search")
                        .param("search", "BK-11111111")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(TENANT_A_BOOKING.toString())));

        when(catalogQueryPort.findNameMatches(TENANT_A, "full groom"))
                .thenReturn(new CatalogQueryPort.CatalogNameMatches(List.of(SERVICE_GROOMING), List.of()));
        mockMvc.perform(get("/api/bookings/search")
                        .param("search", "Full Groom")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(TENANT_A_BOOKING.toString())));
    }

    @Test
    void searchBookingsPaginatesWithCursor() throws Exception {
        // Monday 2026-12-28: 09:00 and 11:00 EST, both inside Alice's working hours
        for (String[] slot : new String[][]{{"2026-12-28T14:00:00Z", "Paginate One"}, {"2026-12-28T16:00:00Z", "Paginate Two"}}) {
            bookingService.createBooking(tenantAPrincipal,
                    new CreateBookingRequest(SERVICE_GROOMING, STAFF_ALICE, Instant.parse(slot[0]), slot[1], null, null),
                    null);
        }

        String firstPage = mockMvc.perform(get("/api/bookings/search")
                        .param("search", "paginate")
                        .param("sort", "CUSTOMER_NAME").param("direction", "ASC").param("limit", "1")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].customerName").value("Paginate One"))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.counts.ALL").value(2))
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(get("/api/bookings/search")
                        .param("search", "paginate")
                        .param("sort", "CUSTOMER_NAME").param("direction", "ASC").param("limit", "1")
                        .param("cursor", JsonPath.<String>read(firstPage, "$.nextCursor"))
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].customerName").value("Paginate Two"))
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void concurrentBookingAttemptsAllowExactlyOneSuccess() throws Exception {
        // 15:30-17:00 EST (20:30-22:00Z) on Monday 2026-12-21
        Instant slotStart = Instant.parse("2026-12-21T20:30:00Z");
        int threads = 10;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                futures.add(pool.submit(() -> {
                    try {
                        barrier.await();
                        bookingService.createBooking(
                                tenantAPrincipal,
                                new CreateBookingRequest(
                                        SERVICE_GROOMING, STAFF_ALICE, slotStart,
                                        "Customer " + idx, "Pet " + idx, null),
                                null
                        );
                        successes.incrementAndGet();
                    } catch (ConflictException ex) {
                        conflicts.incrementAndGet();
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                }));
            }
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            pool.shutdown();
        }

        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(threads - 1);
    }

    @Test
    void concurrentRetriesWithSameIdempotencyKeyCreateExactlyOneBooking() throws Exception {
        // Monday 2027-01-04 09:00-10:30 EST
        CreateBookingRequest request = new CreateBookingRequest(
                SERVICE_GROOMING, STAFF_ALICE, Instant.parse("2027-01-04T14:00:00Z"), "Retry Rita", null, null);
        String key = "retry-" + UUID.randomUUID();
        int threads = 6;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<UUID>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    barrier.await();
                    return bookingService.createBooking(tenantAPrincipal, request, key).id();
                }));
            }
            List<UUID> ids = new ArrayList<>();
            for (Future<UUID> f : futures) {
                ids.add(f.get());
            }
            assertThat(ids).hasSize(threads).containsOnly(ids.get(0));
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void reusingIdempotencyKeyForDifferentRequestIsRejected() throws Exception {
        String key = "reuse-" + UUID.randomUUID();
        bookingService.createBooking(tenantAPrincipal, new CreateBookingRequest(
                SERVICE_GROOMING, STAFF_ALICE, Instant.parse("2027-01-04T19:00:00Z"), "Key Kim", null, null), key);

        mockMvc.perform(post("/api/bookings")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody("2027-01-04T20:30:00Z"))
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void sequentialOverlappingBookingIsRejected() throws Exception {
        // Monday 2027-01-04 11:00-12:30 EST, then 12:00 EST overlaps it
        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody("2027-01-04T16:00:00Z"))
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody("2027-01-04T17:00:00Z"))
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_UNAVAILABLE"));
    }

    @Test
    void bookingWithUnassignedStaffIsRejected() throws Exception {
        String body = """
                {"serviceId": "%s", "staffId": "%s", "startAt": "2027-01-11T14:00:00Z", "customerName": "X"}
                """.formatted(SERVICE_GROOMING, UUID.randomUUID());
        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STAFF_NOT_ASSIGNED"));
    }

    @Test
    void pastSlotsAreNeitherOfferedNorBookable() throws Exception {
        // Monday 2026-11-30 09:00 EST is before the fixed clock
        mockMvc.perform(get("/api/services/" + SERVICE_GROOMING + "/available-staff")
                        .param("startAt", "2026-11-30T14:00:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody("2026-11-30T14:00:00Z"))
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_IN_PAST"));
    }

    @Test
    void staffRoleCannotCancelBookings() throws Exception {
        mockMvc.perform(post("/api/bookings/" + TENANT_A_BOOKING + "/cancel")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-staff"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/bookings/" + TENANT_A_BOOKING)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-staff"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void calendarFeedIsTenantScopedAndValidatesRange() throws Exception {
        mockMvc.perform(get("/api/bookings")
                        .param("from", "2026-12-21T00:00:00Z").param("to", "2026-12-22T00:00:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(TENANT_A_BOOKING.toString())))
                .andExpect(jsonPath("$[*].tenantId", everyItem(is(TENANT_A.toString()))));

        mockMvc.perform(get("/api/bookings")
                        .param("from", "2026-12-22T00:00:00Z").param("to", "2026-12-21T00:00:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/bookings")
                        .param("from", "2026-01-01T00:00:00Z").param("to", "2026-12-31T00:00:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void malformedRequestsReturn400InsteadOf500() throws Exception {
        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        mockMvc.perform(get("/api/services/" + SERVICE_GROOMING + "/available-staff")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/services/not-a-uuid/available-staff")
                        .param("startAt", "2026-12-21T14:00:00Z")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/bookings/search")
                        .param("limit", "abc")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/bookings/" + TENANT_A_BOOKING))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody("2027-01-18T14:00:00Z")))
                .andExpect(status().isUnauthorized());
    }

    private static String bookingBody(String startAt) {
        return """
                {"serviceId": "%s", "staffId": "%s", "startAt": "%s", "customerName": "Test Customer"}
                """.formatted(SERVICE_GROOMING, STAFF_ALICE, startAt);
    }
}
