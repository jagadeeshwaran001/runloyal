# RunLoyal — Multi-Tenant Service, Staff Availability & Booking Platform

A production-minded, **Spec-Driven** multi-tenant SaaS admin platform for pet-service businesses, built with **Java 21 + Spring Boot 3.4 + Spring Cloud Microservices (Eureka + API Gateway)**, **PostgreSQL 16**, **Okta OIDC / OAuth 2.0**, and **React + TypeScript**.

## Documentation Map

- **[Backend README](./backend/README.md)** — Microservices architecture, Eureka (host `:7658`), API Gateway (host `:7657`), Aggregated OpenAPI/Swagger, standalone `backend/docker-compose.yml`, transactions, multithreading, and Maven test suite.
- **[Frontend README](./frontend/README.md)** — React + TypeScript Calendar-First Admin Portal, Okta SPA PKCE setup, and local dev/build commands.
- **[Architecture & Technical Notes](./docs/architecture.md)** — One-page architecture diagram plus deep-dive notes on server-side tenant isolation, booking concurrency, and timezone handling.
- **[Specifications (`specs/`)](./specs/)** — Complete Spec-Driven Development (SDD) artifacts (`00-constitution.md` through `08-tasks.md` and `05-api-contracts.yaml`).
- **[AI Usage Log](./AI_USAGE.md)** — Responsible AI usage disclosure.

## Quick Start

1. **Start the Backend Stack (Standalone Docker Compose):**

   All backend credentials come from environment variables (read by `application.yml`, no `.env` file). With the BFF login, the Okta **Client ID and Client Secret are set on the backend (`api-gateway`) only**. See **[Backend README → Running Locally](./backend/README.md#running-locally-with-standalone-backend-docker-compose)** for the Okta app setup, the full variable table, and Linux / macOS / Windows commands. Quick version:

   **Linux / macOS:**
   ```bash
   export OKTA_ISSUER_URI="https://your-okta-domain.okta.com/oauth2/default"
   export OKTA_CLIENT_ID="your-okta-client-id"
   export OKTA_CLIENT_SECRET="your-okta-client-secret"
   ```

   **Windows (PowerShell):**
   ```powershell
   $env:OKTA_ISSUER_URI="https://your-okta-domain.okta.com/oauth2/default"
   $env:OKTA_CLIENT_ID="your-okta-client-id"
   $env:OKTA_CLIENT_SECRET="your-okta-client-secret"
   ```

   **Windows (CMD):**
   ```cmd
   set OKTA_ISSUER_URI=https://your-okta-domain.okta.com/oauth2/default
   set OKTA_CLIENT_ID=your-okta-client-id
   set OKTA_CLIENT_SECRET=your-okta-client-secret
   ```

   Then start the stack:
   ```bash
   cd backend
   docker compose up --build
   ```
   - Eureka Dashboard: `http://localhost:7658`
   - API Gateway: `http://localhost:7657`
   - Aggregated Swagger UI: `http://localhost:7657/swagger-ui.html`
   - Zipkin Tracing UI: `http://localhost:9411`

   Docker Compose publishes the gateway's container port `8080` on host port `7657` and Eureka's `8761` on `7658`.

2. **Start the Frontend Admin Portal:**
   ```bash
   cd frontend
   # Optional: create frontend/.env with VITE_API_BASE_URL (defaults to http://localhost:7657). No Okta values are needed in the frontend.
   npm install
   npm run dev
   ```
   - Admin Portal: `http://localhost:5173`

## Seeded Test Tenants
- **Happy Paws** (`America/New_York`) — `admin@happypaws.test` (`TENANT_ADMIN`), `staff@happypaws.test` (`STAFF`), Full Grooming (90m), Bath & Dry (45m), 3 staff.
- **Paws & Play** (`America/Los_Angeles`) — `admin@pawsplay.test` (`TENANT_ADMIN`), Dog Training (60m), Nail Trim (30m), 2 staff.

## Roles
| Action | `TENANT_ADMIN` | `STAFF` |
| :--- | :---: | :---: |
| View services, staff, availability, calendar, bookings | ✅ | ✅ |
| Create bookings | ✅ | ✅ |
| Cancel bookings | ✅ | — |
| Create/edit/deactivate services and staff, assign staff, edit availability | ✅ | — |

The UI hides admin-only actions for `STAFF`, and every admin-only endpoint enforces the role server-side (`403 ACCESS_DENIED`).
