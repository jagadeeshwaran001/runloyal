# 03 — Domain & Business Rules Specification

## 1. Core Availability Formula

A staff member `S` is eligible to perform service `V` at requested slot `[startAt, endAt)` if and only if **ALL** of the following hold:

1. **Tenant Ownership:** `V` and `S` belong to the authenticated user's `tenantId`.
2. **Active Service (`ActiveServiceRule`):** `V.status == ACTIVE`.
3. **Active Staff (`ActiveStaffRule`):** `S.status == ACTIVE`.
4. **Service Assignment (`StaffAssignmentRule`):** `(V.id, S.id)` exists in `service_staff`.
5. **Working Hours (`WorkingHoursRule`):** When `[startAt, endAt)` is converted to the tenant's IANA timezone (`ZoneId`), it starts and ends on the same local calendar day `D` and is completely contained within a `WORKING` window for `S` on `D.getDayOfWeek()` (`window.startTime <= localStart && localEnd <= window.endTime`).
6. **Break / Unavailable Exclusion (`BreakExclusionRule`):** `[localStart, localEnd)` does **not** overlap any `BREAK` or `UNAVAILABLE` window for `S` on that day.
7. **Booking Overlap Exclusion (`BookingOverlapRule`):** `[startAt, endAt)` does **not** overlap any existing booking for `S` with `status == CONFIRMED`.

---

## 2. Interval Math (Half-Open `[start, end)`)

All time intervals are modeled as half-open `[start, end)` where `start < end`.

- **Overlap Predicate:**
  ```text
  overlaps(A, B) ⇔ A.start < B.end AND A.end > B.start
  ```
- **Touching Boundaries Allowed:**
  - Booking A `[10:00, 10:30)` and Booking B `[10:30, 11:00)` -> `10:00 < 11:00 && 10:30 > 10:30` is **false** (no conflict).
- **Derived End Time:**
  - `endAt = startAt.plusMinutes(service.durationMinutes)`.
  - Changing `service.durationMinutes` immediately affects all future availability calculations and new bookings, while existing bookings retain their persisted `endAt`.

---

## 3. Timezone Strategy

- **Tenant Local Time:** `tenants.timezone` stores an IANA timezone ID (e.g., `America/New_York`).
- **Recurring Schedules:** `staff_availability` stores `day_of_week` (`1` = Monday .. `7` = Sunday) and local `TIME` (`start_time`, `end_time`).
- **Bookings:** `bookings.start_at` and `bookings.end_at` are stored in PostgreSQL as UTC `TIMESTAMPTZ` and serialized as ISO-8601 UTC (`2026-12-21T14:00:00Z`).
- **Cross-Midnight Guard:** If `[startAt, endAt)` crosses midnight in the tenant's local timezone, it is rejected unless a working window explicitly covers it (default: single-day working windows reject cross-midnight slots).

---

## 4. Validation & Edge-Case Rules

| Entity / Action | Validation Rule | HTTP Status on Failure |
| :--- | :--- | :---: |
| **Service** | `name` non-blank, `category` non-blank, `durationMinutes > 0`, `price >= 0` | `400 Bad Request` |
| **Staff Availability** | `startTime < endTime`; overlapping windows of the same `type` on the same `dayOfWeek` for the same staff member MUST be rejected; `BREAK`/`UNAVAILABLE` windows must lie inside a `WORKING` window and not overlap each other | `400` / `409 Conflict` |
| **Date-Specific Overrides** | Date-specific working/break/unavailable windows (`staff_availability_overrides`) apply on a specific tenant-local date; creating or deleting overrides for past dates is rejected | `400` / `409 Conflict` |
| **Staff Assignment** | Both `serviceId` and `staffId` must belong to the caller's tenant | `404 Not Found` |
| **Create Booking** | `startAt` required and must be in the future (`SLOT_IN_PAST`); `customerName` non-blank; all 7 eligibility rules re-validated server-side inside transaction lock | `400` / `404` / `409 Conflict` |
| **Calendar Range Query** | `from < to` and span at most 62 days | `400 Bad Request` |
| **Cancel Booking** | Only `CONFIRMED` bookings can be cancelled; cancelling sets `status = CANCELLED` and immediately frees the slot for future bookings | `409 Conflict` if already cancelled |
| **Concurrent Booking** | Two simultaneous requests for the same staff & overlapping slot: at most ONE succeeds (`201`), all others fail (`409 Conflict`) | `409 Conflict` |
