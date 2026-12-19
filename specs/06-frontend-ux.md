# 06 — Frontend Calendar-First Admin Portal Specification

## 1. Architecture & Auth
- **Stack:** React 18 + TypeScript + Vite + Tailwind CSS + TanStack Query v5 + React Router (lazy-loaded routes, `ErrorBoundary`, `NotFoundPage`).
- **Auth (BFF HttpOnly Cookie):** No Okta SDK or tokens in browser storage (`localStorage`/`sessionStorage`). The SPA checks authentication via `GET /api/me` (`credentials: 'include'`). Unauthenticated users see `SignInCard` linking to `${VITE_API_BASE_URL}/oauth2/authorization/okta`; sign-out submits `POST ${VITE_API_BASE_URL}/logout`.
- **API Client:** Typed fetch client targeting `VITE_API_BASE_URL` (default `http://localhost:7657`), sending `credentials: 'include'` and `X-Correlation-Id`.
- **Header Context:** Calls `GET /api/me` on boot to display the active **Tenant Name**, **Timezone**, **User Name**, and **Role** badge, and hides admin-only controls for `STAFF`.

---

## 2. Primary Screens & Workflows

### 2.1 Services Calendar (Default Route: `/calendar`)
- **Views:** Week view (default, required) + Day view toggle.
- **Navigation:** Previous / Next week (or day) + **Today** button.
- **Filters:** Filter by **Service** and/or **Staff**.
- **Visual States:**
  - **Available:** Clean clickable slot cells (light emerald/slate hover).
  - **Booked:** Solid colored block showing Service Name, Staff Name, Customer/Pet, and time range.
  - **Break / Unavailable / OFF:** Distinct hatched/muted gray block (non-clickable).
- **Create Booking Flow (Click Available Slot):**
  1. Clicking an available slot opens the **Create Booking Modal** with `startAt` pre-populated in the tenant's timezone.
  2. Admin selects a **Service** (active services only).
  3. Frontend immediately queries `GET /api/services/{serviceId}/available-staff?startAt=...` and populates the **Eligible Staff** dropdown (showing clear empty-state messaging if no staff are eligible).
  4. Admin enters `customerName` (required), `petName` (optional), `notes` (optional), and confirms.
  5. Frontend submits `POST /api/bookings` with an auto-generated `Idempotency-Key` UUID.
  6. On `201`, TanStack Query invalidates calendar queries and the slot immediately renders as **Booked**. On `409 Conflict`, displays the server's conflict message cleanly.
- **Booking Detail Drawer (Click Booked Block):**
  - Displays full booking details, status badge, and a **Cancel Booking** action (`POST /api/bookings/{id}/cancel`) that immediately frees the slot on the calendar.

### 2.2 Staff Availability Calendar (`/availability`)
- **Week View:** Rows = Staff members, Columns = Mon–Sun. Displays working hours (e.g., `09:00–18:00`) and distinct `OFF` badges for non-working days.
- **Day Detail Drawer/View:** Clicking a staff member + day opens the detailed timeline showing **Working Hours**, **Breaks**, **Date-Specific Overrides**, and **Confirmed Bookings**, plus forms to add/delete weekly or date-specific windows (past dates are blocked from editing).

### 2.3 Services Catalog & Service Detail View (`/services`, `/services/:id`)
- Fresha-inspired original catalog UI (cards/table) with search, category/status filters, keyset pagination, duration, price, and `ACTIVE`/`INACTIVE` status.
- Create/Edit Service modal + deactivate action.
- **Service Detail View:** Service metadata, assigned staff list with assign/unassign controls, and upcoming bookings for that service.

### 2.4 Staff Management (`/staff`)
- Staff list with status badges, Create/Edit modal, activate/deactivate toggle, and service assignment checkboxes.
