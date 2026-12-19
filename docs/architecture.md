# Architecture & Technical Notes

## One-Page System Architecture

```mermaid
flowchart TB
    FE["React + TypeScript Admin Portal (:5173)<br/>Okta PKCE SPA"]
    OKTA["Okta OIDC / OAuth 2.0"]
    GW["api-gateway (host :7657 → :8080)<br/>Edge JWT Validation + Header Stripping + Swagger"]
    EUR["discovery-server (host :7658 → :8761)<br/>Netflix Eureka"]
    TIS["tenant-identity-service (random port)"]
    CSS["catalog-staff-service (random port)"]
    BKS["booking-service (random port)<br/>Availability Engine + Locks + Outbox"]
    PG[("PostgreSQL 16 (:5432)<br/>tenant_db | catalog_db | booking_db")]

    FE <--> OKTA
    FE -->|"Bearer JWT"| GW
    GW <--> EUR
    TIS <--> EUR
    CSS <--> EUR
    BKS <--> EUR
    GW --> TIS
    GW --> CSS
    GW --> BKS
    BKS -->|"relayed user JWT"| CSS
    BKS -->|"relayed user JWT"| TIS
    CSS -->|"relayed user JWT"| TIS
    TIS --> PG
    CSS --> PG
    BKS --> PG
```

## 1. Server-Side Tenant Isolation
- `api-gateway` strips any browser-supplied `X-Tenant-Id`, `X-User-Id`, or `X-User-Role` headers before forwarding.
- Every downstream microservice validates the Okta JWT independently and resolves `TenantPrincipal` from `tenant-identity-service` using the JWT `sub` claim.
- All JPA queries filter by server-resolved `tenantId`; cross-tenant ID lookups return `404 Not Found` to prevent IDOR and resource enumeration.
- Service-to-service calls to `/internal/**` are authenticated: the caller's `@LoadBalanced RestClient` relays the end user's access token (`BearerTokenRelayInterceptor`). `catalog-staff-service` takes the tenant from that token rather than a request parameter, and `tenant-identity-service` only resolves the subject of the presented token. There is no unauthenticated path to another tenant's data, even from inside the network.
- Principal resolution is not cached by default (`app.identity-cache-ttl-seconds: 0`), so deactivating a user takes effect on their next request.

## 1a. Role-Based Access Control
- `TENANT_ADMIN`: full management of services, staff, assignments, availability, and booking cancellation.
- `STAFF`: read access to the catalog, availability, and calendar, and may create bookings. Cancelling a booking is an admin decision, enforced by `@PreAuthorize("hasRole('TENANT_ADMIN')")`.
- The SPA hides admin-only controls for `STAFF` using `/api/me`; the backend remains the source of truth.

## 2. Booking Concurrency & Double-Booking Prevention
- **Layer 1 (Locking):** `StaffBookingLockStrategy` acquires a transaction-scoped `pg_advisory_xact_lock(hashtext(tenantId:staffId))` inside `booking-service`'s `@Transactional` boundary.
- **Layer 2 (Server-Side Re-Validation):** Inside the lock, `BookingService` re-evaluates all `AvailabilityRule` beans (`ActiveServiceRule`, `ActiveStaffRule`, `WorkingHoursRule`, `BreakExclusionRule`, `BookingOverlapRule`) using half-open `[start, end)` interval math.
- **Layer 3 (Database Constraint):** PostgreSQL `EXCLUDE USING GIST (tenant_id WITH =, staff_id WITH =, tstzrange(start_at, end_at, '[)') WITH &&) WHERE (status = 'CONFIRMED')` guarantees at most one overlapping confirmed booking can ever commit.
- **Idempotency:** Requests with the same `Idempotency-Key` are serialized on a transaction-scoped lock for that key before the key is looked up, so concurrent retries return the original booking instead of failing. The record is written in the same transaction as the booking. Reusing a key for a different service, staff member or start time returns `409 IDEMPOTENCY_KEY_REUSED`. The SPA keeps one key per booking attempt.
- **Past slots:** Booking creation rejects start times that are not in the future (`409 SLOT_IN_PAST`), and the available-staff lookup returns no staff for past slots. "Now" comes from an injectable `Clock`.
- **Availability windows:** Edits lock the staff row (`PESSIMISTIC_WRITE`) so concurrent inserts cannot create overlapping windows. BREAK and UNAVAILABLE windows must lie inside a WORKING window and must not overlap each other. A WORKING window that still contains breaks cannot be deleted.
- **Local/H2 mode:** The `ReentrantLock` fallback is released only after the transaction completes (`TransactionSynchronization.afterCompletion`), matching the semantics of the advisory lock.

## 3. Timezone Handling Strategy
- Each tenant stores an IANA timezone (`tenants.timezone`, e.g., `America/New_York`, `America/Los_Angeles`).
- Recurring staff working hours and breaks are stored as tenant-local wall-clock `TIME` + `day_of_week`.
- Bookings are stored as UTC `TIMESTAMPTZ` (`start_at`, `end_at`).
- Availability evaluation converts the candidate UTC `[startAt, endAt)` to the tenant's `ZoneId` to validate working hours and breaks, and compares UTC intervals directly against existing bookings.
- The SPA renders every calendar, including the Services Calendar, Staff Availability and the booking wizard, in the tenant timezone from `/api/me`, not the browser's zone. Day columns are tenant calendar dates, and a clicked cell's date and time are passed to the wizard as tenant-local wall-clock values.

## 4. Error Contract
- All errors are RFC 7807 `ProblemDetail` responses with a stable `code`. Malformed JSON returns `400 MALFORMED_REQUEST`. Missing, mistyped or invalid parameters return `400 VALIDATION_ERROR`. An unknown path returns `404`, a wrong method `405`, and a wrong content type `415`. Only unexpected failures return `500 INTERNAL_ERROR`, and those are logged with a stack trace.
