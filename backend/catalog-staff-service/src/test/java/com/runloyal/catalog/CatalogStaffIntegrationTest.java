package com.runloyal.catalog;

import com.jayway.jsonpath.JsonPath;
import com.runloyal.catalog.domain.AvailabilityType;
import com.runloyal.catalog.service.StaffManagementService;
import com.runloyal.catalog.web.dto.AvailabilityWindowRequest;
import com.runloyal.common.exception.ConflictException;
import com.runloyal.common.pagination.CursorCodec;
import com.runloyal.common.pagination.SortDirection;
import com.runloyal.common.security.TenantIdentityPort;
import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.common.security.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CatalogStaffIntegrationTest {

    private static final UUID TENANT_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID TENANT_B_SERVICE = UUID.fromString("22222222-1000-0000-0000-000000000001");
    private static final UUID TENANT_A_ALICE = UUID.fromString("11111111-2000-0000-0000-000000000001");
    private static final UUID TENANT_A_BOB = UUID.fromString("11111111-2000-0000-0000-000000000002");
    private static final UUID TENANT_A_CHARLIE = UUID.fromString("11111111-2000-0000-0000-000000000003");
    private static final UUID TENANT_A_GROOMING = UUID.fromString("11111111-1000-0000-0000-000000000001");
    private static final UUID TENANT_B_DIANA = UUID.fromString("22222222-2000-0000-0000-000000000001");
    private static final UUID BOB_WEDNESDAY_WORKING = UUID.fromString("11111111-3000-0000-0000-000000000007");
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StaffManagementService staffManagementService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private TenantIdentityPort tenantIdentityPort;

    @BeforeEach
    void setupIdentities() {
        when(tenantIdentityPort.resolveByOktaSubject("okta|happypaws-admin"))
                .thenReturn(Optional.of(new TenantPrincipal(
                        UUID.randomUUID(), TENANT_A, "Happy Paws", "okta|happypaws-admin",
                        "admin@happypaws.test", "Admin", UserRole.TENANT_ADMIN, ZoneId.of("America/New_York"))));

        when(tenantIdentityPort.resolveByOktaSubject("okta|happypaws-staff"))
                .thenReturn(Optional.of(new TenantPrincipal(
                        UUID.randomUUID(), TENANT_A, "Happy Paws", "okta|happypaws-staff",
                        "staff@happypaws.test", "Alice", UserRole.STAFF, ZoneId.of("America/New_York"))));
    }

    @Test
    void tenantACannotReadTenantBService() throws Exception {
        mockMvc.perform(get("/api/services/" + TENANT_B_SERVICE)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void listServicesReturnsOnlyTenantAServices() throws Exception {
        mockMvc.perform(get("/api/services")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].tenantId").value(TENANT_A.toString()));
    }

    @Test
    void staffRoleCannotCreateService() throws Exception {
        mockMvc.perform(post("/api/services")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Deluxe Spa","category":"Grooming","durationMinutes":60,"price":90.00,"status":"ACTIVE"}
                                """)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-staff"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsOverlappingWorkingAvailabilityWindow() throws Exception {
        mockMvc.perform(post("/api/staff/" + TENANT_A_ALICE + "/availability")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dayOfWeek":1,"startTime":"10:00","endTime":"12:00","type":"WORKING"}
                                """)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isConflict());
    }

    @Test
    void searchServicesPaginatesWithCursorAndReturnsTenantScopedCounts() throws Exception {
        String firstPage = mockMvc.perform(get("/api/services/search")
                        .param("sort", "NAME").param("direction", "ASC").param("limit", "1")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Bath & Dry"))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.counts.ALL").value(2))
                .andExpect(jsonPath("$.counts.ACTIVE").value(2))
                .andExpect(jsonPath("$.counts.INACTIVE").value(0))
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(get("/api/services/search")
                        .param("sort", "NAME").param("direction", "ASC").param("limit", "1")
                        .param("cursor", JsonPath.<String>read(firstPage, "$.nextCursor"))
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Full Grooming"))
                .andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void searchServicesFiltersAndSortsOnServer() throws Exception {
        mockMvc.perform(get("/api/services/search")
                        .param("sort", "PRICE").param("direction", "DESC")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("Full Grooming"))
                .andExpect(jsonPath("$.items[1].name").value("Bath & Dry"));

        mockMvc.perform(get("/api/services/search")
                        .param("search", "BATH")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Bath & Dry"))
                .andExpect(jsonPath("$.counts.ALL").value(1));

        mockMvc.perform(get("/api/services/search")
                        .param("status", "INACTIVE")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.counts.ALL").value(2));
    }

    @Test
    void searchStaffPaginatesInDescendingOrderAndMatchesEmail() throws Exception {
        String firstPage = mockMvc.perform(get("/api/staff/search")
                        .param("sort", "NAME").param("direction", "DESC").param("limit", "2")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("Charlie Reid"))
                .andExpect(jsonPath("$.items[1].name").value("Bob Carter"))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(get("/api/staff/search")
                        .param("sort", "NAME").param("direction", "DESC").param("limit", "2")
                        .param("cursor", JsonPath.<String>read(firstPage, "$.nextCursor"))
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Alice Morgan"))
                .andExpect(jsonPath("$.hasMore").value(false));

        mockMvc.perform(get("/api/staff/search")
                        .param("search", "bob@")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Bob Carter"));
    }

    @Test
    void rejectsCursorReusedWithDifferentSort() throws Exception {
        String firstPage = mockMvc.perform(get("/api/staff/search")
                        .param("sort", "NAME").param("limit", "1")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(get("/api/staff/search")
                        .param("sort", "EMAIL").param("limit", "1")
                        .param("cursor", JsonPath.<String>read(firstPage, "$.nextCursor"))
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/staff/search")
                        .param("limit", "500")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidServiceDurationAndPrice() throws Exception {
        mockMvc.perform(post("/api/services")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Bad","category":"Grooming","durationMinutes":0,"price":-5.00,"status":"ACTIVE"}
                                """)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void breakMustFallInsideWorkingWindow() throws Exception {
        // Charlie has no WORKING window on Saturday (6)
        addWindow(TENANT_A_CHARLIE, "{\"dayOfWeek\":6,\"startTime\":\"12:00\",\"endTime\":\"13:00\",\"type\":\"BREAK\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        // Partially outside Charlie's Monday 10:00-18:00 window
        addWindow(TENANT_A_CHARLIE, "{\"dayOfWeek\":1,\"startTime\":\"09:30\",\"endTime\":\"10:30\",\"type\":\"UNAVAILABLE\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void breakAndUnavailableWindowsCannotOverlapEachOther() throws Exception {
        addWindow(TENANT_A_CHARLIE, "{\"dayOfWeek\":1,\"startTime\":\"12:00\",\"endTime\":\"12:30\",\"type\":\"BREAK\"}")
                .andExpect(status().isCreated());
        addWindow(TENANT_A_CHARLIE, "{\"dayOfWeek\":1,\"startTime\":\"12:15\",\"endTime\":\"13:00\",\"type\":\"UNAVAILABLE\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AVAILABILITY_OVERLAP"));
        addWindow(TENANT_A_CHARLIE, "{\"dayOfWeek\":1,\"startTime\":\"15:00\",\"endTime\":\"16:00\",\"type\":\"UNAVAILABLE\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void workingWindowWithNestedBreakCannotBeDeleted() throws Exception {
        addWindow(TENANT_A_BOB, "{\"dayOfWeek\":3,\"startTime\":\"12:00\",\"endTime\":\"13:00\",\"type\":\"BREAK\"}")
                .andExpect(status().isCreated());
        mockMvc.perform(delete("/api/staff/" + TENANT_A_BOB + "/availability/" + BOB_WEDNESDAY_WORKING)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AVAILABILITY_IN_USE"));
    }

    @Test
    void concurrentOverlappingWindowInsertsAdmitExactlyOne() throws Exception {
        int threads = 6;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger created = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    try {
                        barrier.await();
                        staffManagementService.addAvailability(TENANT_A, TENANT_A_BOB, new AvailabilityWindowRequest(
                                (short) 7, LocalTime.of(9, 0), LocalTime.of(12, 0), AvailabilityType.WORKING));
                        created.incrementAndGet();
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
        assertThat(created.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(threads - 1);
    }

    @Test
    void staffRoleCannotEditAvailability() throws Exception {
        mockMvc.perform(post("/api/staff/" + TENANT_A_CHARLIE + "/availability")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dayOfWeek\":2,\"startTime\":\"09:00\",\"endTime\":\"10:00\",\"type\":\"WORKING\"}")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-staff"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantACannotReadTenantBStaff() throws Exception {
        mockMvc.perform(get("/api/staff/" + TENANT_B_DIANA)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/staff/" + TENANT_B_DIANA + "/availability")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidStaffPayloads() throws Exception {
        mockMvc.perform(post("/api/staff")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"not-an-email\",\"status\":\"ACTIVE\"}")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mockMvc.perform(post("/api/staff")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{broken")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void internalEndpointsRequireAuthenticationAndDeriveTenantFromToken() throws Exception {
        mockMvc.perform(get("/internal/catalog/availability-context")
                        .param("serviceId", TENANT_B_SERVICE.toString()).param("dayOfWeek", "1"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/services"))
                .andExpect(status().isUnauthorized());

        // A tenantId query parameter is ignored: tenant A's token cannot reach tenant B's service
        mockMvc.perform(get("/internal/catalog/availability-context")
                        .param("tenantId", "22222222-2222-2222-2222-222222222222")
                        .param("serviceId", TENANT_B_SERVICE.toString()).param("dayOfWeek", "1")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/internal/catalog/availability-context")
                        .param("serviceId", TENANT_A_GROOMING.toString()).param("dayOfWeek", "1")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceId").value(TENANT_A_GROOMING.toString()));
    }

    @Test
    void searchServicesFiltersByCategoryAndAssignedStaff() throws Exception {
        mockMvc.perform(get("/api/services/search")
                        .param("category", "grooming")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2));

        // Charlie is only assigned to Bath & Dry
        mockMvc.perform(get("/api/services/search")
                        .param("staffId", TENANT_A_CHARLIE.toString())
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Bath & Dry"))
                .andExpect(jsonPath("$.counts.ALL").value(1));
    }

    @Test
    void searchRejectsTamperedCursorAndOversizedTerm() throws Exception {
        String tamperedCursor = CursorCodec.encode("PRICE", SortDirection.ASC, UUID.randomUUID(), "not-a-number");
        mockMvc.perform(get("/api/services/search")
                        .param("sort", "PRICE")
                        .param("direction", "ASC")
                        .param("cursor", tamperedCursor)
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/services/search")
                        .param("search", "x".repeat(101))
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void availabilityOverridesForPastDatesAreRejected() throws Exception {
        LocalDate yesterday = LocalDate.now(NEW_YORK).minusDays(1);
        addOverride(TENANT_A_CHARLIE, yesterday, "09:00", "12:00", "WORKING")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void dateOverrideAddsWorkingHoursToThatDateOnly() throws Exception {
        // Alice has no weekly Saturday hours; give her one specific Saturday.
        LocalDate saturday = LocalDate.now(NEW_YORK).plusWeeks(5).with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));

        addOverride(TENANT_A_ALICE, saturday, "13:00", "14:00", "BREAK")
                .andExpect(status().isBadRequest());
        addOverride(TENANT_A_ALICE, saturday, "09:00", "15:00", "WORKING")
                .andExpect(status().isCreated());
        addOverride(TENANT_A_ALICE, saturday, "13:00", "14:00", "BREAK")
                .andExpect(status().isCreated());
        addOverride(TENANT_A_ALICE, saturday, "14:00", "16:00", "WORKING")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AVAILABILITY_OVERLAP"));

        String onDate = mockMvc.perform(get("/internal/catalog/availability-context")
                        .param("serviceId", TENANT_A_GROOMING.toString()).param("date", saturday.toString())
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> aliceTypes = JsonPath.read(onDate,
                "$.assignedStaff[?(@.staffId == '" + TENANT_A_ALICE + "')].windows[*].type");
        assertThat(aliceTypes).containsExactlyInAnyOrder("WORKING", "BREAK");

        String weekly = mockMvc.perform(get("/internal/catalog/availability-context")
                        .param("serviceId", TENANT_A_GROOMING.toString()).param("dayOfWeek", "6")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> weeklyTypes = JsonPath.read(weekly,
                "$.assignedStaff[?(@.staffId == '" + TENANT_A_ALICE + "')].windows[*].type");
        assertThat(weeklyTypes).isEmpty();

        mockMvc.perform(get("/api/staff/" + TENANT_A_ALICE + "/availability/overrides")
                        .param("from", saturday.toString()).param("to", saturday.toString())
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void staffRoleCannotEditAvailabilityOverrides() throws Exception {
        mockMvc.perform(post("/api/staff/" + TENANT_A_CHARLIE + "/availability/overrides")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + LocalDate.now(NEW_YORK).plusDays(10)
                                + "\",\"startTime\":\"09:00\",\"endTime\":\"10:00\",\"type\":\"WORKING\"}")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-staff"))))
                .andExpect(status().isForbidden());
    }

    private ResultActions addOverride(UUID staffId, LocalDate date, String start, String end, String type) throws Exception {
        return mockMvc.perform(post("/api/staff/" + staffId + "/availability/overrides")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"" + end
                        + "\",\"type\":\"" + type + "\"}")
                .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))));
    }

    private ResultActions addWindow(UUID staffId, String body) throws Exception {
        return mockMvc.perform(post("/api/staff/" + staffId + "/availability")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))));
    }
}
