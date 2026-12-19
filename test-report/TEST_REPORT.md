# RunLoyal Machine Test — QA Test Report

**Requirement source:** `RunLoyal_Machine_Test_Multi_Tenant_Service_Staff_Booking.pdf` (8 pages)
**System under test:** `/Users/in000214-jagadeeshwaran/Documents/runloyal` (Spring Boot microservices + React/TS portal)
**Test date:** 19 Dec 2026
**Tester:** AI testing agent

---

## 0. Retest after fixes (19 Dec 2026)

**All 15 defects have been fixed and re-verified. Every automated check passes and the calendar-first portal now meets §3.**

| Metric | Before fixes | After fixes |
|---|---|---|
| Backend tests (`mvn test`) | 20 / 20 | **48 / 48** (incl. 3 Testcontainers-PostgreSQL concurrency tests) |
| Frontend `tsc -b` + `vite build` | Pass | **Pass** |
| Black-box API checks (real Postgres, via gateway) | 131 assertions: 118 pass, 13 fail | **152 assertions: 152 pass** (`e2e.py` 124/124, `e2e2.py` 28/28) |
| UI flows exercised in the browser | 4 | **10**, as TENANT_ADMIN and as STAFF |
| Open defects | 3 High · 5 Medium · 8 Low/Info | **0** |

`e2e2.py` was rewritten with strict post-fix assertions and now covers 28 checks instead of 7. On the first run, AUTH-22 failed only because my assertion rejected any body containing "pawsplay", and the error's `instance` field echoes the request path. The response was a correct 403 with no tenant B data. I tightened the assertion to look for tenant B's ID and email, re-verified it, and recorded the result in `harness/results2.json`.

### Defect status

| ID | Fix | Evidence |
|---|---|---|
| DEF-01 | The Services Calendar computes days and cells as tenant-timezone dates (`ymdInZone`/`minutesInZone` in `lib/format.ts`). Clicking a cell passes the tenant wall-clock time to the wizard. | Browser in IST, tenant NY: the 14:00 NY booking renders on Monday at 14:00. Clicking Tue 22 Dec 09:00 opened `/bookings/new?date=2026-12-22&time=09:00`, with 09:00–09:45 preselected. ![calendar](screenshots/after-services-calendar.png) ![wizard](screenshots/after-new-booking-from-calendar.png) |
| DEF-02 | 30-minute cells are shaded as available, fully booked, break, unavailable, off hours or past, with a legend (`lib/availability.ts`). Only available cells are clickable. | Week of 21 Dec: 81 available, 13 booked, 2 break and 72 closed cells. The week of 19 Dec also marks elapsed slots as past. |
| DEF-03 | Staff Availability has three views. **Team week** puts each staff member in a row with working hours, breaks, time off and booking counts. Clicking a cell drills into the **Day** view, which shows working, break, unavailable and booked periods. **Weekly schedule** is the admin editor. The `?date=` URL parameter is honoured in every view. | ![team week](screenshots/after-staff-team-week.png) ![day](screenshots/after-staff-day.png) |
| DEF-04 | New `UpcomingBookings` component on the service and staff detail pages. The staff profile shows weekly availability inline, and the service page has a "Book" button. | ![staff](screenshots/after-staff-details.png) ![service](screenshots/after-service-details.png) |
| DEF-05 | `/internal/**` now requires a JWT. The calling service relays the user's bearer token (`BearerTokenRelayInterceptor`), and the internal catalog endpoint derives the tenant from it; the `tenantId` parameter is gone. The internal identity endpoint returns 403 if the path subject differs from the token's subject. | AUTH-13/14: no token gives 401. AUTH-20: tenant A's token asking for B's service gives 404 with no B data. AUTH-21/22/23 pass. |
| DEF-06 | `GlobalExceptionHandler` maps unreadable or malformed bodies (400 `MALFORMED_REQUEST`), type mismatches, missing parameters or headers, method validation errors, 404 no-resource, 405 and 415. | SVC-08/10/14, CAL-21/22 and BKG-21/22 now return 400. ERR-01..05 return 415, 405, 400, 404 and 400. |
| DEF-07 | Idempotency is serialised with a per-(tenant, key) advisory lock, then the key is looked up. Reusing a key for a different slot returns 409 `IDEMPOTENCY_KEY_REUSED`. The UI derives a stable key per service, staff and slot selection, so double-clicks and retries reuse it. | BKG-26: 8 concurrent retries all got 201 with the same booking. BKG-29 passes, plus the Testcontainers test. |
| DEF-08 | The identity cache TTL is configurable (`app.identity-cache-ttl-seconds`) and defaults to 0. | AUTH-19: deactivation gives an immediate 403 on catalog and booking. AUTH-24: re-activation restores access immediately. |
| DEF-09 | Calendar queries require `from < to` and a range of at most 62 days. | BKG-27/28: 400 |
| DEF-10 | Past slots are rejected with 409 `SLOT_IN_PAST`, and availability returns no staff for past slots. A `Clock` bean makes this testable. | BKG-23/30/31 |
| DEF-11 | The READMEs, `frontend/.env.example`, `docs/architecture.md` and the client's default base URL all use 7657/7658. A roles table was added. | Docs reviewed |
| DEF-12 | Decision documented: STAFF can view everything and create bookings; only TENANT_ADMIN can cancel (`@PreAuthorize`). The portal hides admin-only controls from STAFF. | RBAC-01/02/03. As STAFF in the browser, the services, staff, staff detail and weekly-schedule pages show no edit, add or delete controls. The service page shows "Book" only and booking detail shows no "Cancel". ![staff role](screenshots/after-staff-role-service-details.png) ![staff role booking](screenshots/after-staff-role-booking-details.png) |
| DEF-13 | `addAvailability` and `deleteAvailability` take a `PESSIMISTIC_WRITE` lock on the staff row before checking for overlaps. | AV-CONC: 6 concurrent overlapping inserts produced 1×201 and 5×409, leaving exactly 1 row. |
| DEF-14 | BREAK and UNAVAILABLE windows must sit inside a WORKING window (400) and can't overlap each other (409). Deleting a WORKING window that contains them returns 409 `AVAILABILITY_IN_USE`. | AV-BRK, AV-OVL, AV-DEL and AV-UNAV pass |
| DEF-15 | The wizard shows "Checking…" until the timezone and slots load, with no zero-length labels. The client redirects to sign-in on 401. The batch-slots endpoint remains an optional enhancement. | Observed in the browser. The 401 redirect was checked by code review only. |

### New automated tests
- **booking-service (19 tests):** concurrent idempotency, key reuse, sequential overlap, unassigned staff, past slot, staff cancel 403, calendar validation, malformed input 400, unauthenticated 401. Plus `PostgresBookingConcurrencyTest` (Testcontainers 1.21.4): an advisory lock under 12 threads, idempotent retries, and the `EXCLUDE` constraint.
- **catalog-staff-service (17 tests):** break inside working hours, BREAK/UNAVAILABLE overlap, deleting a window with nested windows (409), concurrent window inserts, staff edit 403, cross-tenant staff 404, invalid staff payloads, and internal-endpoint auth with tenant derivation.
- **tenant-identity-service:** internal subject lookup restricted to the token's own subject.

### Still not covered
Real Okta sign-in, `docker compose up --build` from scratch, DST transitions and accessibility remain out of scope, as in §6.

---

> Sections 1–7 below are the **original (before-fix) report**, kept for traceability.

## 1. Verdict

**The backend passes the core requirements. The admin portal partially passes.**

- **Core business logic is correct and robust.** Tenant isolation, the availability engine, server-side booking re-validation and double-booking prevention were tested against real PostgreSQL through the API gateway. They behaved correctly in every case, including 25 simultaneous booking requests and a direct SQL insert that bypassed the app.
- **The calendar-first portal (Section 3) is the weakest area.** Three defects are rated High:
  1. The Services Calendar draws bookings in the *browser's* timezone instead of the tenant's, so bookings land on the wrong day and hour when the two differ.
  2. The Services Calendar doesn't show Available or Unavailable/Break periods.
  3. The Staff Availability calendar doesn't use staff-as-rows, has no day view, and shows no booked periods.
- **API error handling:** malformed input returns **HTTP 500 instead of 400** in 7 scenarios.
- **Security:** internal service endpoints are unauthenticated and take `tenantId` as a query parameter. Defence in depth against cross-tenant access depends entirely on network isolation.

| Metric | Result |
|---|---|
| Candidate's own backend tests (`mvn test`, 6 modules) | **20 / 20 pass** |
| Frontend `tsc -b` + `vite build` | **Pass** (0 type errors) |
| Black-box API checks run by me (real Postgres, via gateway) | **131 assertions: 118 pass, 13 fail** (+3 behavioural observations) |
| UI flows exercised in the browser | 4 (calendar, availability calendar, booking wizard, booking success) |
| Defects logged | 3 High · 5 Medium · 8 Low/Info |

---

## 2. Test approach & environment

| Layer | How it was tested |
|---|---|
| Static review | All backend (≈110 Java files, Flyway SQL) and frontend (≈2.8k LOC TSX) sources reviewed against every PDF section |
| Unit/integration | `mvn -B test` (H2 in-memory, mocked JWT) |
| Build | `mvn package -DskipTests`; `tsc -b`; `vite build` |
| **Live API (black-box)** | Separate copy of the stack: Eureka on :18761, gateway on :18080, 3 services, **PostgreSQL 16 with the production Flyway migrations, including the `btree_gist` EXCLUDE constraint**, and `BOOKING_LOCK_MODE=postgres`. Your running Docker stack was not touched. |
| Auth | No Okta credentials were available, so a **local mock OIDC issuer** (RS256, JWKS, discovery) was used. The backend validates tokens through `issuer-uri` exactly as it would with Okta. This also allowed forged, expired, wrong-issuer and `alg=none` tokens. |
| UI | Vite dev server (:5174) pointing at the test stack, driven in a real browser. The browser timezone was **IST (UTC+5:30)** and the tenant timezone **America/New_York**. |

The harness is saved in `test-report/harness/`: `mock_oidc.py`, `start.sh`, `e2e.py`, `e2e2.py`, and the raw output files `run1.txt` and `run2.txt`.

---

## 3. Requirement traceability matrix

Legend: ✅ Pass · ⚠️ Partial · ❌ Fail · ⏸ Not verifiable in this environment

### 2.1 Authentication & Authorization
| Requirement | Status | Evidence |
|---|---|---|
| Okta used; no custom username/password | ✅ | `@okta/okta-react` PKCE SPA; backend is a pure OAuth2 resource server |
| Protected portal routes | ✅ | `ProtectedShell` gates all routes; shows Okta sign-in when unauthenticated |
| Backend validates access tokens | ✅ | AUTH-01..03, 16, 17: no token, forged signature, `alg=none`, expired and wrong issuer all return **401** at the gateway; direct service call without a token returns 401 (AUTH-12) |
| User derived from token | ✅ | `JwtTenantContextFilter` resolves the `sub` claim through tenant-identity-service; unprovisioned subject returns **403** (AUTH-06) |
| Roles TENANT_ADMIN & STAFF | ✅ | STAFF gets 403 on service/staff/availability writes (AUTH-09..11). STAFF *can* create and cancel any booking in the tenant (observation; the spec doesn't say) |
| Tenant context server-side; browser tenantId not trusted | ✅ | Spoofed `X-Tenant-Id` is ignored (AUTH-07); `tenantId` in POST bodies is ignored (TEN-20, BKG-14) |
| Real Okta login end-to-end | ⏸ | Needs real Okta credentials. Code path reviewed only. |

### 2.2 Multi-Tenancy
| Requirement | Status | Evidence |
|---|---|---|
| ≥2 tenants seeded with the specified data | ✅ | Happy Paws (Full Grooming, Bath & Dry, 3 staff); Paws & Play (Dog Training, Nail Trim, 2 staff) |
| Tenant A cannot **read** B resources | ✅ | TEN-01..08, 19, 21: services, staff, availability, bookings, available-staff and calendar feed all return 404 with no data leaked |
| Tenant A cannot **update/delete** B resources | ✅ | TEN-09..15: B's data verified unchanged afterwards |
| Tenant A cannot **book against** B resources | ✅ | TEN-16 (B service: 404), TEN-17 (B staff on A service: 409), TEN-18 (cancel B booking: 404) |
| Isolation at every internal layer | ⚠️ | **DEF-05**: `/internal/**` endpoints are `permitAll` and trust a `tenantId` query parameter |

### 2.3 Services
| Requirement | Status | Evidence |
|---|---|---|
| Fields name, description, category, durationMinutes, price, status | ✅ | SVC-01 |
| Required, positive-duration and non-negative-price validation | ✅ | SVC-02..07, 09 return 400; DB `CHECK` constraints also present |
| Invalid enum or malformed JSON | ❌ | SVC-08, SVC-10 return **500** (DEF-06) |
| Update / deactivate | ✅ | SVC-11, SVC-12 (DELETE is a soft-deactivate) |

### 2.4 Staff
| Requirement | Status | Evidence |
|---|---|---|
| Create, edit, activate/deactivate | ✅ | STF-01..05 |
| Assign one or more services | ✅ | STF-06, 07, 16; UI available on both staff profile and service edit pages |
| View profile + current availability | ⚠️ | The profile only *links* to the availability page; it doesn't show availability itself (DEF-04) |
| Inactive staff never offered | ✅ | CAL-11, CAL-12 |

### 2.5 Staff Availability
| Requirement | Status | Evidence |
|---|---|---|
| Recurring weekly working hours | ✅ | STF-08, STF-15; seed matches the PDF table (Mon/Tue/Fri 09–18, Wed OFF, Thu 10–19) |
| Breaks / unavailable periods subtract from schedule | ✅ | CAL-04, BKG-10 (BREAK); AV-UNAV (UNAVAILABLE) |
| Overlapping windows on the same day rejected | ✅ | STF-09, STF-12 return 409; touching windows allowed (STF-10) |
| start < end, valid dayOfWeek | ✅ | STF-13, STF-14 |

### 3.1 Services Calendar
| Requirement | Status | Evidence |
|---|---|---|
| Week view (required); Day view | ✅ | Both present |
| Prev/next/Today navigation | ✅ | Present |
| Booking blocks against time slots | ⚠️ | Rendered, but in the **browser timezone** (DEF-01) |
| Distinguish Available / Booked / Unavailable-Break | ❌ | Only booked blocks are drawn; no availability or break shading (DEF-02) |
| Click available slot opens Create Booking | ⚠️ | Opens the wizard with date/time prefilled. Every empty cell is clickable even when nobody is available, and the clicked local time is reinterpreted as tenant time (DEF-01) |
| Click booking opens details | ✅ | Navigates to `/bookings/:id` |
| Filter by service and/or staff | ✅ | Service checkboxes (client-side) plus staff dropdown (server-side `staffId`); API filters verified (BKG-24, 25) |

### 3.2 Staff Availability Calendar
| Requirement | Status | Evidence |
|---|---|---|
| Week view with **each staff member as a row** | ❌ | One staff member at a time via a dropdown, with days as columns (DEF-03) |
| Working hours per day; OFF days distinct | ✅ | Green blocks and a grey "OFF" overlay |
| Click staff/day opens detailed day calendar | ❌ | No click handler and no day view (DEF-03) |
| Day view shows available, breaks **and booked** periods | ❌ | Bookings are never shown on this calendar (DEF-03) |

### 3.3 Service Detail View
| Requirement | Status | Evidence |
|---|---|---|
| Category, duration, price, status | ✅ | |
| Assigned staff list | ✅ | SVC-15 |
| Upcoming availability/booking view | ❌ | Missing (DEF-04) |
| Edit service and manage staff assignment | ✅ | "Edit Service" / "Manage Staff" go to a form with assign/unassign |

### 4. Booking Workflow
| Step | Status | Evidence |
|---|---|---|
| 1–3: select slot, form prefilled, service preselected | ✅ | Wizard honours `?date=&time=&serviceId=` |
| 4: eligible staff calculated | ✅ | Slot grid calls `/available-staff` per slot and shows the eligible staff names correctly (screenshot) |
| 5–6: customer/pet entry, confirm | ✅ | Completed in the browser (booking BK-CC19C774) |
| 7: backend re-validates immediately before create | ✅ | `BookingService.createBooking` re-runs every rule inside the per-staff advisory lock |
| 8: calendar refreshes and slot blocked | ✅ | Booking wizard: 16:00 and 16:30 slots switched to "Not available" after booking; API check BKG-05 |
| Booking fields (id, tenantId server-side, serviceId, staffId, startAt in UTC, derived endAt, status, customerName, petName) | ✅ | BKG-01..03, BKG-14 (client-supplied `endAt` and `status` ignored) |

### 5. Availability Calculation Rules (Happy Paws, Mon 21 Dec 2026, NY time)
| Rule | Status | Evidence |
|---|---|---|
| Service assignment | ✅ | CAL-10: unassigned Bob never offered for Bath & Dry |
| Within working hours | ✅ | CAL-07, CAL-08 |
| Entire duration must fit | ✅ | CAL-06: 16:30–18:00 fits Alice exactly but not Bob (ends 17:00) |
| Existing booking excluded | ✅ | CAL-02, CAL-03 |
| **Touching boundaries allowed** `[start,end)` | ✅ | CAL-01 (ends at 10:30 booking), CAL-05 (starts at break end), BKG-07 |
| Break excluded | ✅ | CAL-04 |
| Inactive staff never returned | ✅ | CAL-11 |
| Wrong tenant never returned | ✅ | TEN-08 |
| OFF day | ✅ | CAL-09 (Wednesday) |
| Inactive service | ✅ | CAL-14, CAL-15 |
| Duration change affects future availability | ✅ | CAL-13 (90 → 120 min removes the 16:30 slot) |
| Cancel frees slot | ✅ | BKG-16..18 |
| Tenant timezone strategy | ✅ | CAL-16..20: LA tenant evaluated in America/Los_Angeles, including a UTC date rollover (Mon 16:00 LA = Tue 00:00Z) |

### 6. API surface
All 18 suggested endpoints exist with the suggested paths, plus `GET /services/{id}`, `GET /staff/{id}` and `DELETE /staff/{id}/availability/{windowId}`.

### 8. Technical expectations
| Item | Status | Notes |
|---|---|---|
| Java 17+ / Spring Boot | ✅ | Java 21, Boot 3.4 |
| React + TypeScript | ✅ | |
| PostgreSQL | ✅ | 16 |
| Okta OIDC | ✅ | |
| Docker Compose | ✅ | `backend/docker-compose.yml`; stack currently running |
| OpenAPI/Swagger | ✅ | DOC-01..04: aggregated Swagger UI at the gateway |
| Migrations | ✅ | Flyway per service |
| Structured errors & meaningful status codes | ⚠️ | RFC 7807 ProblemDetail, but bad input often returns **500** (DEF-06) |
| Server-side validation | ✅ | Business rules are all server-side |

### 9. Concurrency, Validation & Edge Cases
| Case | Status | Evidence |
|---|---|---|
| Two admins book same staff/time simultaneously: at most one succeeds | ✅ | **CON-01**: 25 identical concurrent requests gave 1×201, 24×409. **CON-02**: 20 concurrent *overlapping* requests (different services and start times) gave 1×201. **CON-03**: different staff don't block each other |
| Database-level guarantee | ✅ | **CON-04**: a direct SQL insert of an overlapping CONFIRMED row is rejected by `no_overlapping_confirmed_bookings`. **CON-05**: no overlaps left in the DB after all tests |
| Unassigned staff / beyond working window / over break / inactive service / inactive staff | ✅ | BKG-08..11, CAL-12, CAL-15 |
| Cancel makes slot available again | ✅ | BKG-17, BKG-18 |
| Duration change affects availability | ✅ | CAL-13 |
| Timezone strategy documented | ✅ | `docs/architecture.md` §3 (tenant IANA zone, wall-clock TIME windows, UTC TIMESTAMPTZ bookings) |
| Cross-tenant IDs return 403/404 without exposing data | ✅ | All TEN-* checks |

### 10. Automated testing (candidate's suite) vs required matrix
| Required test | Covered? | Notes |
|---|---|---|
| Tenant A cannot read B service/staff/booking | ⚠️ | Service ✅, booking ✅, **staff ❌ not tested** |
| Eligible staff returned for valid slot | ✅ | |
| Booked slot excluded | ✅ | |
| Slot crossing break excluded | ✅ | |
| Slot exceeding working hours excluded | ✅ | |
| Booking creates and appears on calendar | ⚠️ | Asserts the slot becomes blocked, but never queries `GET /api/bookings` |
| Overlapping booking rejected | ⚠️ | Only covered inside the concurrency test; no sequential overlap test |
| Concurrent attempts cannot both succeed | ⚠️ | Runs on **H2 with an in-JVM `ReentrantLock`** (`app.locking.mode=local`). The production Postgres advisory lock and EXCLUDE constraint are never exercised by the suite. I verified the Postgres path manually (CON-01..05). |
| Unauthenticated request rejected | ⚠️ | Only on tenant-identity-service; not on catalog/booking/gateway |
| Service/staff CRUD validation | ⚠️ | Service ✅; **staff validation ❌ not tested** |

### 12. Deliverables
| Deliverable | Status |
|---|---|
| Source repo | ✅ (not a git repository locally) |
| README with setup/run | ⚠️ Present, but the documented ports are wrong (DEF-11) |
| DB migrations | ✅ |
| Docker / Compose | ✅ |
| Automated tests | ✅ (gaps above) |
| API docs (OpenAPI) | ✅ |
| Architecture diagram | ✅ Mermaid in `docs/architecture.md` (lists ports 8081–8083, but services actually use random ports) |
| AI_USAGE.md | ✅ |
| Seed data, 2 tenants | ✅ |
| Technical notes (isolation, concurrency, timezone) | ✅ |
| No committed secrets | ✅ Only `.env.example` templates contain values; real `.env` files exist locally and must not be committed |

### 13. Acceptance criteria
| # | Criterion | Status |
|---|---|---|
| 1 | Log in through Okta and reach the protected portal | ⏸ Not verifiable without credentials (code path correct; JWT validation proven with a mock issuer) |
| 2 | Two tenants, data isolated | ✅ |
| 3 | Create and edit services | ✅ |
| 4 | Create/edit staff and assign services | ✅ |
| 5 | Define weekly hours and breaks/unavailable periods | ✅ |
| 6 | View staff availability in a calendar | ⚠️ DEF-03 |
| 7 | View service bookings in a calendar | ⚠️ DEF-01, DEF-02 |
| 8 | Click an available slot and create a booking | ⚠️ Works via the wizard; calendar click has DEF-01/02 issues |
| 9 | Booking immediately blocks the slot | ✅ |
| 10 | Backend never offers ineligible staff | ✅ |
| 11 | Two overlapping bookings for one staff member can't both be created | ✅ |
| 12 | Tests cover critical availability and tenant-isolation rules | ✅ (gaps noted in §10) |
| 13 | Runs locally from the instructions | ⚠️ Runs, but the README ports don't match compose (DEF-11) |

---

## 4. Defect log

### DEF-01 — HIGH — Services Calendar uses the browser timezone, not the tenant timezone
- **Where:** `frontend/src/pages/ServicesCalendarPage.tsx` (`getHours()`, `isSameDay`, `startOfDay`, `toLocalInput`)
- **Repro:** Browser in IST, tenant Happy Paws (America/New_York). Open the Services Calendar for the week of 21 Dec.
- **Actual:** A Monday 14:00 NY booking is drawn at the top of **Tuesday** labelled "00:30". Monday 09:00–12:00 NY bookings render below the 08:00–20:00 grid and are clipped. Clicking a cell sends the *browser-local* time to `/bookings/new?time=`, which then interprets it as *tenant* time, so the clicked slot and the booked slot differ.
- **Expected:** The calendar grid uses the tenant timezone, as the booking wizard already does (`me.timezone`).
- **Evidence:** ![Services calendar](screenshots/services-calendar-timezone-bug.png)

### DEF-02 — HIGH — Services Calendar doesn't distinguish Available / Booked / Unavailable-Break (§3.1)
- Only CONFIRMED booking chips are drawn. There is no shading for staff working hours, breaks or OFF time. Every empty future cell is clickable even when no staff member is available. The "calendar reflects real availability" goal in §1 is only met inside the booking wizard.

### DEF-03 — HIGH — Staff Availability Calendar is missing required behaviours (§3.2)
- It shows one staff member at a time (dropdown) instead of **each staff member as a row**.
- There is **no click-through to a day view**, and no day view exists.
- **Booked periods are never shown**; only the WORKING/BREAK/UNAVAILABLE templates are.
- **Evidence:** ![Staff availability](screenshots/staff-availability-calendar.png)

### DEF-04 — MEDIUM — Service detail has no upcoming availability/booking view (§3.3); staff profile has no inline availability (§2.4)
- `ServiceDetailsPage.tsx` shows only info and assigned staff. `StaffDetailsPage.tsx` links to `/availability` instead of showing the staff member's current availability.

### DEF-05 — MEDIUM (security, defence in depth) — Internal endpoints are unauthenticated and take tenantId from the caller
- `CommonSecurityConfig` sets `"/internal/**"` to `permitAll()`.
- `GET /internal/catalog/availability-context?tenantId=<B>&serviceId=…` returned tenant B's service, staff and working hours with **no token** (AUTH-13).
- `GET /internal/users/by-subject/{sub}` returned user ID, tenant, email and role with **no token** (AUTH-14).
- The gateway doesn't route `/internal/**` (AUTH-15), and compose doesn't publish service ports, so exposure is limited to anything on the Docker network. That still conflicts with the PDF's red flag about trusting a supplied tenantId, and with zero-trust claims in the docs.
- **Fix:** add service-to-service auth (client-credentials JWT or mTLS), or forward the user JWT and derive the tenant from it.

### DEF-06 — MEDIUM — Malformed client input returns HTTP 500 instead of 400
- **Root cause:** `GlobalExceptionHandler` has a catch-all `@ExceptionHandler(Exception.class)` and doesn't extend `ResponseEntityExceptionHandler`. Spring's built-in 400 mappings for `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException` and `MissingServletRequestParameterException` are therefore swallowed.
- **Failing checks:** SVC-08 (bad enum), SVC-10 (malformed JSON), SVC-14 (non-UUID path), CAL-21 (`startAt` without offset), CAL-22 (missing `startAt`), BKG-21 (missing `to`), BKG-22 (malformed booking JSON).

### DEF-07 — MEDIUM — Idempotency-Key isn't safe under concurrent retries; UI never reuses keys
- 8 concurrent POSTs with the same `Idempotency-Key` returned 1×201 and 7×409, instead of all returning the same booking (BKG-26).
- `api/client.ts` generates a new key on every `createBooking` call, so the feature doesn't protect real UI retries such as double-clicks or network retries.

### DEF-08 — MEDIUM — Deactivated users keep API access for up to 60 s
- `RemoteTenantIdentityAdapter` caches the principal for 60 s in catalog and booking services. After setting the user INACTIVE, `/api/me` returned 403 immediately, but `/api/services` still returned 200 (AUTH-19).

### DEF-09 — LOW — Calendar range isn't validated
- `GET /api/bookings?from > to` returns 200 with an empty list (BKG-27). There is no maximum range, so very large ranges are allowed.

### DEF-10 — LOW — Bookings in the past are accepted by the API
- `POST /api/bookings` for 2020-01-06 returned 201 (BKG-23). The UI hides past slots, but the server doesn't enforce it.

### DEF-11 — LOW — Documentation and config port drift
- The root and backend READMEs and `frontend/.env.example` say gateway `:8080`, Eureka `:8761` and Swagger `http://localhost:8080/swagger-ui.html`.
- `docker-compose.yml` actually publishes the gateway on **7657** and Eureka on **7658**.
- An evaluator following the README gets a frontend that can't reach the API. Your local `frontend/.env` already uses 7657.

### DEF-12 — LOW — STAFF role has full booking rights
- A STAFF user can create and cancel **any** booking in the tenant (RBAC-01/02). The spec doesn't define STAFF permissions, but the decision should be documented or restricted. The portal also shows admin-only edit and add buttons to STAFF users, which then fail with 403.

### DEF-13 — LOW — Availability-window overlap check isn't concurrency-safe
- `StaffManagementService.addAvailability` does check-then-insert with no DB exclusion constraint. Two parallel requests could both insert overlapping windows.

### DEF-14 — LOW — Breaks aren't validated against working windows
- A BREAK on a day with no working hours is accepted (AV-EXTRA). This is harmless to the calculation but confusing in the UI.

### DEF-15 — INFO — Frontend UX/performance notes
- While `/api/me` is loading, the booking wizard briefly shows every slot as "Not available" with a zero-length range (e.g. "08:00 – 08:00") instead of "Checking…".
- The wizard makes 23 parallel `/available-staff` calls per date change. A batch "slots for a day" endpoint would scale better (optional enhancement in §16).
- `api/client.ts` doesn't handle 401 by redirecting to sign-in when a token expires mid-session.

---

## 5. Strengths observed
- Clear domain separation: an open/closed `AvailabilityRule` chain, and controllers kept thin with logic in services.
- Three layers of double-booking protection: a transaction-scoped `pg_advisory_xact_lock` per (tenant, staff), rule re-validation inside the lock, and a PostgreSQL `EXCLUDE USING GIST` constraint. All three were verified live.
- Correct half-open interval maths, including every boundary case in the PDF.
- A sound timezone model (tenant IANA zone, wall-clock TIME templates, UTC instants), verified across two zones and a UTC date rollover.
- Tenant ID is always derived server-side; there were no IDOR findings on the public API surface.
- The booking wizard is polished and timezone-correct.

## 6. Not tested / limitations
- **Real Okta sign-in** (no credentials). A mock RS256 OIDC issuer was used instead.
- **`docker compose up --build` from scratch.** Your stack was already running, so I didn't rebuild it to avoid disruption. All service jars and Dockerfile build stages compile.
- **DST transitions.** Seed dates are in December (no DST boundary).
- **Responsive/mobile layout and accessibility** were not assessed in depth.

## 7. Recommended fix priority
1. DEF-01: make the Services Calendar tenant-timezone aware.
2. DEF-02 and DEF-03: availability shading on the Services Calendar; staff-as-rows week view with day drill-down showing bookings.
3. DEF-06: map Spring's 400-class exceptions in `GlobalExceptionHandler`.
4. DEF-05: authenticate `/internal/**`.
5. DEF-11: fix the README and `.env.example` ports.
6. Add missing automated tests: cross-tenant staff, staff validation, sequential overlap, and a Testcontainers-Postgres concurrency test.

## Appendix — re-running the black-box suite
```bash
cd test-report/harness
python3 -m venv /tmp/rl-venv && /tmp/rl-venv/bin/pip install pyjwt cryptography
mkdir -p /tmp/rl-test && cp mock_oidc.py e2e.py e2e2.py start.sh /tmp/rl-test/
(cd ../../backend && mvn -q package -DskipTests)
/tmp/rl-venv/bin/python /tmp/rl-test/mock_oidc.py &      # mock issuer on :19000
bash /tmp/rl-test/start.sh &                             # Postgres :55432, Eureka :18761, gateway :18080
sleep 90 && /tmp/rl-venv/bin/python /tmp/rl-test/e2e.py && /tmp/rl-venv/bin/python /tmp/rl-test/e2e2.py
```
