# 07 — Testing & Acceptance Specification

All tests MUST run deterministically via `mvn test` using **JUnit 5**, **Spring Boot Test**, **Testcontainers (PostgreSQL 16)**, and mocked Okta JWTs (`SecurityMockMvcRequestPostProcessors.jwt()`).

---

## 1. Critical Test Matrix

| ID | Area | Test Scenario | Expected Result | Priority |
| :--- | :--- | :--- | :--- | :---: |
| **T-01** | Auth | Unauthenticated request to `/api/services`, `/api/bookings`, `/api/me` | `401 Unauthorized` | Critical |
| **T-02** | RBAC | `STAFF` user attempts `POST /api/services` or `POST /api/staff` | `403 Forbidden` | Critical |
| **T-03** | Tenant Isolation | Tenant A user requests Tenant B's service, staff, or booking ID (read/update/delete/book) | `404 Not Found` (zero data leak) | Critical |
| **T-04** | Header Spoofing | Tenant A sends `X-Tenant-Id: <TenantB>` header | Ignored; scoped strictly to Tenant A | Critical |
| **T-05** | Availability | Valid slot within working hours, active & assigned staff, no breaks/bookings | Staff returned in eligible list | Critical |
| **T-06** | Availability | Slot overlaps an existing `CONFIRMED` booking | Staff excluded | Critical |
| **T-07** | Availability | Slot touches boundary of existing booking (`end == nextStart`) | Staff **included** | Critical |
| **T-08** | Availability | Slot crosses a `BREAK` or `UNAVAILABLE` window | Staff excluded | Critical |
| **T-09** | Availability | Slot extends beyond staff `WORKING` hours | Staff excluded | Critical |
| **T-10** | Availability | Inactive staff, inactive service, or unassigned staff | Excluded / rejected | Critical |
| **T-11** | Booking Lifecycle | Create booking -> appears on `GET /api/bookings` -> cancel -> slot becomes available again | `201` -> visible -> `200` cancelled -> eligible again | High |
| **T-12** | Duration Change | Service duration updated from 60m to 90m | Future availability checks enforce 90m fit | High |
| **T-13** | Concurrency | **10 concurrent threads** (`ExecutorService` + `CyclicBarrier`) book same staff & overlapping slot simultaneously | **Exactly 1** returns `201`, **9** return `409 Conflict` | Critical |
| **T-14** | Multithreading | Concurrent requests from Tenant A & Tenant B on shared async pools | Zero `TenantContext` cross-contamination | Critical |
| **T-15** | Validation | Negative price, 0 duration, `startTime >= endTime`, overlapping availability windows | `400 Bad Request` / `409 Conflict` | Medium |

---

## 2. Final Acceptance Criteria Checklist
- [x] Okta BFF login (`RUNLOYAL_SESSION` HttpOnly cookie + PKCE) reaches protected admin portal; unauthenticated API calls return `401`.
- [x] At least two seeded tenants (`Happy Paws`, `Paws & Play`) remain strictly isolated.
- [x] Services, Staff, Assignments, Weekly Availability/Breaks, and Date-Specific Overrides CRUD work end-to-end.
- [x] Services Calendar (Week/Day) and Staff Availability Calendar (Week/Day) reflect real availability.
- [x] Creating a booking from an available calendar slot immediately blocks that slot.
- [x] Concurrent overlapping bookings cannot both succeed (verified by advisory lock + Postgres `EXCLUDE USING GIST` + test `T-13`).
- [x] Backend runs standalone via `backend/docker-compose.yml` with Eureka (host `:7658`), API Gateway (host `:7657`), and Zipkin (`:9411`), configured via host environment variables + `application.yml`.
- [x] Separate `backend/README.md`, `frontend/README.md`, root `README.md`, `docs/architecture.md`, and `AI_USAGE.md` are complete.
