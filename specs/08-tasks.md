# 08 — Spec-Driven Implementation Tasks

Each task maps directly to `specs/00`–`specs/07`. Execute in order and verify tests at each milestone.

---

## Milestone 1: Multi-Module Maven Parent & `platform-common` (`specs/00`, `02`)
- [x] Initialize `backend/pom.xml` (Java 21, Spring Boot 3.4.x, Spring Cloud 2024.0.x, Resilience4j, Flyway, Testcontainers).
- [x] Build `platform-common`:
  - [x] `TenantPrincipal`, `TenantContextHolder`, `ContextPropagatingTaskDecorator`
  - [x] `TimeInterval` (half-open `[start, end)` overlap math)
  - [x] `CorrelationIdFilter`, `GlobalExceptionHandler` (RFC 7807 `ProblemDetail`)
  - [x] Shared Okta JWT resource server security auto-configuration & `TenantIdentityClient` port

## Milestone 2: Infrastructure Microservices (`specs/01`)
- [x] `discovery-server`: Eureka Server (`:8761`), `/actuator/health`, multi-stage `Dockerfile`.
- [x] `api-gateway`: Spring Cloud Gateway (`:8080`), Eureka routes, header-stripping filter, Okta JWT edge validation, CORS, aggregated Swagger UI, multi-stage `Dockerfile`.

## Milestone 3: `tenant-identity-service` (`specs/02`, `04`)
- [x] Flyway `V1__init_tenant_schema.sql` & `V2__seed_tenants.sql` (`Happy Paws`, `Paws & Play`).
- [x] `GET /api/me` and `GET /internal/users/by-subject/{oktaSubject}`.
- [x] Multi-stage `Dockerfile` + integration tests (`T-01`, `T-04`).

## Milestone 4: `catalog-staff-service` (`specs/03`, `04`, `05`)
- [x] Flyway `V1__init_catalog_schema.sql` & `V2__seed_catalog.sql` (services, staff, assignments, schedules, breaks, outbox).
- [x] Services CRUD, Staff CRUD, Service-Staff assignments, Staff Availability CRUD (with overlap rejection).
- [x] Internal endpoint `GET /internal/catalog/availability-context`.
- [x] Transactional Outbox writer + relay executor.
- [x] Multi-stage `Dockerfile` + integration tests (`T-02`, `T-03`, `T-15`).

## Milestone 5: `booking-service` (`specs/00`, `03`, `04`, `05`)
- [x] Flyway `V1__init_booking_schema.sql` (with `btree_gist` exclusion constraint, `idempotency_records`, `outbox_events`) & `V2__seed_bookings.sql`.
- [x] SOLID Availability Engine (`AvailabilityRule` chain: `ActiveServiceRule`, `ActiveStaffRule`, `StaffAssignmentRule`, `WorkingHoursRule`, `BreakExclusionRule`, `BookingOverlapRule`).
- [x] Bounded thread pools (`availabilityIoExecutor`, `availabilityComputeExecutor`, `outboxRelayExecutor`, `auditEventExecutor`) with `ContextPropagatingTaskDecorator`.
- [x] `BookingFactory`, `PostgresAdvisoryLockStrategy`, idempotency, Outbox, cancellation.
- [x] Multi-stage `Dockerfile` + full unit, Testcontainers integration, and multithreaded concurrency stress tests (`T-05`–`T-14`).

## Milestone 6: Backend Docker Compose (`specs/01`)
- [x] `backend/docker/postgres/init-databases.sql` (creates `tenant_db`, `catalog_db`, `booking_db` + `btree_gist`).
- [x] `backend/docker-compose.yml` configured via host environment variables + `application.yml` (no backend `.env` file).
- [x] Verify full backend stack boots cleanly and registers in Eureka (host `:7658`), serves Swagger via Gateway (host `:7657`), and exports traces to Zipkin (`:9411`).

## Milestone 7: Frontend Admin Portal (`specs/06`)
- [x] Scaffold `frontend/` (React + TypeScript + Vite + Tailwind + TanStack Query + BFF HttpOnly cookie auth).
- [x] Typed API client aligned with `specs/05-api-contracts.yaml`.
- [x] Services Calendar (Week/Day, filters, Create Booking modal, Booking Detail drawer + Cancel).
- [x] Staff Availability Calendar (Week grid, Day detail, manage weekly hours/breaks and date-specific overrides, past-date blocking).
- [x] Services Catalog (with search/filters/keyset pagination) & Service Detail View + Staff Management.

## Milestone 8: Documentation & Final Verification (`specs/07`)
- [x] Write `README.md`, `backend/README.md`, `frontend/README.md`, `docs/architecture.md`, and `AI_USAGE.md`.
- [x] Run full `mvn test` and frontend typecheck/build; verify every checkbox in `specs/07-testing-acceptance.md`.

## Milestone 9: Production Hardening, Resilience & Observability
- [x] BFF OAuth2 Login on `api-gateway` with PKCE (`S256`), `RUNLOYAL_SESSION` `HttpOnly` `SameSite=Lax` cookie, `TokenRelay=`, and OIDC logout (removed browser token storage).
- [x] Resilience4j Circuit Breakers and Rate Limiters on `api-gateway` (`/fallback/{service}`, `GatewayRateLimiterFilter`, GET `Retry`) and inter-service calls (`catalogService`, `identityService`).
- [x] Distributed tracing with Micrometer Tracing (OpenTelemetry bridge) + Zipkin (`:9411`).
- [x] Database & transaction hardening: Flyway V4 search indexes, `TransactionTemplate` split in `BookingService`, `PESSIMISTIC_WRITE` on booking cancel, HikariCP & Eureka/LB cache tuning.
- [x] Frontend hardening: lazy-loaded routes, `ErrorBoundary`, `NotFoundPage`, `manualChunks`, hidden sourcemaps, and TanStack Query `ApiError`-aware retries.
