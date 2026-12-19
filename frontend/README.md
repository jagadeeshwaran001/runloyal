# RunLoyal Frontend — Calendar-First Admin Portal

React 18 + TypeScript + Vite + Tailwind CSS + TanStack Query. Sign-in uses Okta through the `api-gateway` BFF and an `HttpOnly` session cookie, so there is no Okta SDK or token in the browser.

## Prerequisites
- Node.js 20+
- Backend running via `backend/docker-compose.yml` (gateway published on `http://localhost:7657`), with the Okta Client ID (and Client Secret for an Okta Web Application) set on the backend. See [Backend README](../backend/README.md#running-locally-with-standalone-backend-docker-compose).

## Setup & Run

The only frontend setting is `VITE_API_BASE_URL` (defaults to `http://localhost:7657`). No Okta values are needed here.

```bash
cd frontend
cp .env.example .env   # optional; only needed to change VITE_API_BASE_URL
npm install
npm run dev
```

Open `http://localhost:5173`.

## Production Build & Typecheck

```bash
npm run build
```

## Portal Screens
1. **Services Calendar (`/calendar`):** Week & Day views in the **tenant's timezone**, Prev/Next/Today navigation, Service & Staff filters. Each 30-minute cell is shaded from staff working hours, breaks, time off, and bookings (legend: available / fully booked / break / unavailable / off hours); clicking an available cell opens the booking wizard prefilled with that tenant-local date and time.
2. **Staff Availability (`/availability`):** *Team week* grid (staff rows × days) showing hours, `OFF`, breaks, time off, and booking counts; click a cell for the *Day* view with working, break, unavailable, and booked periods. *Weekly schedule* edits a staff member's recurring windows (admins only).
3. **Services Catalog (`/services`):** Create services, inspect service details (assigned staff, upcoming bookings), and toggle staff assignments.
4. **Staff Management (`/staff`):** Staff profiles with inline weekly availability and upcoming bookings; activate/deactivate booking eligibility.
5. **New Booking (`/bookings/new`):** Slot picker in the tenant timezone; a single `Idempotency-Key` is reused for retries of the same attempt.

Admin-only actions are hidden for the `STAFF` role. An expired session (`401`) redirects to Okta sign-in.
