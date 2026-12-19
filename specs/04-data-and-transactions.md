# 04 — Data Model & Transaction Specification

## 1. Per-Service Database Schemas (PostgreSQL 16 + Flyway)

### 1.1 `tenant_db` (`tenant-identity-service`)
- **`tenants`**:
  - `id UUID PRIMARY KEY`
  - `name VARCHAR(120) NOT NULL`
  - `timezone VARCHAR(64) NOT NULL`
  - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`
- **`users`**:
  - `id UUID PRIMARY KEY`
  - `tenant_id UUID NOT NULL REFERENCES tenants(id)`
  - `okta_subject VARCHAR(128) NOT NULL UNIQUE`
  - `email VARCHAR(255) NOT NULL`
  - `full_name VARCHAR(120) NOT NULL`
  - `role VARCHAR(32) NOT NULL CHECK (role IN ('TENANT_ADMIN', 'STAFF'))`
  - `status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE'))`
  - Index: `idx_users_tenant_id (tenant_id)`

### 1.2 `catalog_db` (`catalog-staff-service`)
- **`services`**:
  - `id UUID PRIMARY KEY`
  - `tenant_id UUID NOT NULL`
  - `name VARCHAR(120) NOT NULL`
  - `description TEXT`
  - `category VARCHAR(80) NOT NULL`
  - `duration_minutes INT NOT NULL CHECK (duration_minutes > 0)`
  - `price NUMERIC(10,2) NOT NULL CHECK (price >= 0)`
  - `status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE'))`
  - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - Index: `idx_services_tenant_status (tenant_id, status)`
- **`staff`**:
  - `id UUID PRIMARY KEY`
  - `tenant_id UUID NOT NULL`
  - `user_id UUID`
  - `name VARCHAR(120) NOT NULL`
  - `email VARCHAR(255)`
  - `status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE'))`
  - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - Index: `idx_staff_tenant_status (tenant_id, status)`
- **`service_staff`**:
  - `tenant_id UUID NOT NULL`
  - `service_id UUID NOT NULL REFERENCES services(id)`
  - `staff_id UUID NOT NULL REFERENCES staff(id)`
  - `PRIMARY KEY (service_id, staff_id)`
  - Indexes: `idx_service_staff_tenant (tenant_id, service_id)`, `idx_service_staff_tenant_staff (tenant_id, staff_id)` (Flyway V4)
- **`staff_availability`**:
  - `id UUID PRIMARY KEY`
  - `tenant_id UUID NOT NULL`
  - `staff_id UUID NOT NULL REFERENCES staff(id)`
  - `day_of_week SMALLINT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7)`
  - `start_time TIME NOT NULL`
  - `end_time TIME NOT NULL`
  - `type VARCHAR(16) NOT NULL CHECK (type IN ('WORKING', 'BREAK', 'UNAVAILABLE'))`
  - `CHECK (start_time < end_time)`
  - Index: `idx_staff_avail_lookup (tenant_id, staff_id, day_of_week)`
- **`staff_availability_overrides`**:
  - `id UUID PRIMARY KEY`
  - `tenant_id UUID NOT NULL`
  - `staff_id UUID NOT NULL REFERENCES staff(id)`
  - `override_date DATE NOT NULL`
  - `start_time TIME NOT NULL`
  - `end_time TIME NOT NULL`
  - `type VARCHAR(16) NOT NULL CHECK (type IN ('WORKING', 'BREAK', 'UNAVAILABLE'))`
  - `CHECK (start_time < end_time)`
  - Index: `idx_staff_avail_override_lookup (tenant_id, staff_id, override_date)`
- **`outbox_events`**:
  - `id UUID PRIMARY KEY`, `tenant_id UUID NOT NULL`, `aggregate_type VARCHAR(64)`, `aggregate_id UUID`, `event_type VARCHAR(64)`, `payload JSONB NOT NULL`, `status VARCHAR(16) DEFAULT 'PENDING'`, `created_at TIMESTAMPTZ DEFAULT now()`, `processed_at TIMESTAMPTZ`

### 1.3 `booking_db` (`booking-service`)
- Extension: `CREATE EXTENSION IF NOT EXISTS btree_gist;`
- **`bookings`**:
  - `id UUID PRIMARY KEY`
  - `tenant_id UUID NOT NULL`
  - `service_id UUID NOT NULL`
  - `staff_id UUID NOT NULL`
  - `start_at TIMESTAMPTZ NOT NULL`
  - `end_at TIMESTAMPTZ NOT NULL`
  - `status VARCHAR(16) NOT NULL CHECK (status IN ('CONFIRMED', 'CANCELLED'))`
  - `customer_name VARCHAR(120) NOT NULL`
  - `pet_name VARCHAR(120)`
  - `notes TEXT`
  - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - `CHECK (start_at < end_at)`
  - **Exclusion Constraint (Database-Level Double-Booking Prevention):**
    ```sql
    CONSTRAINT no_overlapping_confirmed_bookings
    EXCLUDE USING GIST (
      tenant_id WITH =,
      staff_id WITH =,
      tstzrange(start_at, end_at, '[)') WITH &&
    ) WHERE (status = 'CONFIRMED')
    ```
  - Indexes: `idx_bookings_calendar (tenant_id, start_at, end_at)`, `idx_bookings_tenant_created (tenant_id, created_at DESC, id DESC)`, `idx_bookings_tenant_service_start (tenant_id, service_id, start_at)` (Flyway V4)
- **`idempotency_records`**:
  - `idempotency_key VARCHAR(128) NOT NULL`
  - `tenant_id UUID NOT NULL`
  - `booking_id UUID NOT NULL REFERENCES bookings(id)`
  - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - `PRIMARY KEY (tenant_id, idempotency_key)`
- **`outbox_events`**: same structure as `catalog_db.outbox_events`.

---

## 2. Transaction & Concurrency Flow (`POST /api/bookings`)

1. **Idempotency Replay & Pre-Transaction I/O:** Check `idempotency_records` in a short read-only transaction; then fetch service, staff, assignment, and availability windows from `catalog-staff-service` outside any DB transaction (no DB connection or lock held during HTTP I/O).
2. **Programmatic `TransactionTemplate` (`READ_COMMITTED`) on `booking_db`:**
   - Acquire transaction-scoped lock: `SELECT pg_advisory_xact_lock(hashtext(:tenantId || ':' || :staffId))`.
   - Re-check `idempotency_records` under lock; if present, return the previously created booking (or `409 IDEMPOTENCY_KEY_REUSED` if payload differs).
   - Query existing `CONFIRMED` bookings for `(tenantId, staffId)` overlapping `[startAt, endAt)`.
   - Run the full `AvailabilityRule` chain. If any rule fails, throw `SlotUnavailableException` (`409 Conflict`) or `DomainValidationException` (`400`/`404`).
   - Insert `bookings` row via `BookingFactory`.
   - Insert `idempotency_records` (if key provided) and `outbox_events` (`BOOKING_CONFIRMED`) in the **same transaction**.
3. **Commit:** Advisory lock releases automatically. If a PostgreSQL `23P01` (`exclusion_violation`) ever occurs, `GlobalExceptionHandler` maps it to `409 Conflict`.
4. **Cancellation (`POST /api/bookings/{id}/cancel`):** Acquires a `PESSIMISTIC_WRITE` row lock (`findForUpdate`) on the booking before transitioning `CONFIRMED` -> `CANCELLED` to prevent concurrent cancel races.
