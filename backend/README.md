# RunLoyal Backend — Spring Cloud Microservices

## Architecture & Services

| Module | Port | Database | Responsibility |
| :--- | :---: | :--- | :--- |
| `platform-common` | — | — | Shared Okta JWT security, `TenantContextHolder`, `ContextPropagatingTaskDecorator`, `ThreadPoolFactory`, `TimeInterval`, RFC 7807 `ProblemDetail` |
| `discovery-server` | `8761` (host `7658`) | — | Spring Cloud Netflix Eureka Service Registry |
| `api-gateway` | `8080` (host `7657`) | — | Spring Cloud Gateway, edge Okta JWT validation, spoofed-header stripping (`X-Tenant-Id`), CORS, aggregated Swagger UI |
| `tenant-identity-service` | `0` (random) | `tenant_db` | Tenants (IANA timezone), Users (`okta_subject`, `role`), `GET /api/me` |
| `catalog-staff-service` | `0` (random) | `catalog_db` | Services CRUD, Staff CRUD, Service-Staff assignments, Weekly Working Hours & Breaks, Transactional Outbox |
| `booking-service` | `0` (random) | `booking_db` | SOLID Availability Engine, multithreaded evaluation, Bookings CRUD/Cancel, Advisory Locks + PostgreSQL `EXCLUDE USING GIST`, Idempotency, Outbox |

## Running Locally with Standalone Backend Docker Compose

All backend credentials and settings are read from environment variables through `${VAR:default}` placeholders in each service's `application.yml`. No `.env` file is used. Set the variables in the **same terminal** you run `docker compose` from; Docker Compose passes them into the containers.

### 1. Configure the Okta application (BFF)

The browser never sees a token. `api-gateway` acts as a Backend-for-Frontend: it runs the Okta login, keeps the tokens server-side, and gives the browser an `HttpOnly` `RUNLOYAL_SESSION` cookie. So the Okta client credentials belong to the **backend (`api-gateway`) only**, never the frontend.

In the Okta Admin Console (**Applications → Applications**), create/use a **Web Application** (Authorization Code + Client Secret):
- **Sign-in redirect URI:** `http://localhost:7657/login/oauth2/code/okta`
- **Sign-out redirect URI:** `http://localhost:5173/`
- **Grant type:** Authorization Code (PKCE `S256` is also sent by the gateway)
- **Client ID** and **Client secret** are under **General → Client Credentials**.
- **Issuer URI:** **Security → API → Authorization Servers** (for example `https://dev-123456.okta.com/oauth2/default`).

(`client-authentication-method: client_secret_basic` is already configured in `api-gateway/src/main/resources/application.yml`.)

### 2. Environment variables

| Variable | Used by | Required | Default |
| :--- | :--- | :---: | :--- |
| `OKTA_ISSUER_URI` | All services | Yes | placeholder |
| `OKTA_CLIENT_ID` | `api-gateway` | Yes | placeholder |
| `OKTA_CLIENT_SECRET` | `api-gateway` | Yes | empty |
| `DB_USERNAME` / `DB_PASSWORD` | Postgres + services | No | `runloyal` / `runloyal` |
| `FRONTEND_URL` | `api-gateway` (post-login/logout redirect) | No | `http://localhost:5173` |
| `CORS_ALLOWED_ORIGINS` | `api-gateway` | No | `http://localhost:5173` |
| `COOKIE_SECURE` | `api-gateway` (set `true` behind HTTPS) | No | `false` |

**Linux / macOS (bash/zsh):**
```bash
export OKTA_ISSUER_URI="https://your-okta-domain.okta.com/oauth2/default"
export OKTA_CLIENT_ID="your-okta-client-id"
export OKTA_CLIENT_SECRET="your-okta-client-secret"
# Optional overrides:
# export DB_USERNAME="runloyal"
# export DB_PASSWORD="runloyal"
# export FRONTEND_URL="http://localhost:5173"
# export CORS_ALLOWED_ORIGINS="http://localhost:5173"
# export COOKIE_SECURE="false"
```

**Windows (PowerShell):**
```powershell
$env:OKTA_ISSUER_URI="https://your-okta-domain.okta.com/oauth2/default"
$env:OKTA_CLIENT_ID="your-okta-client-id"
$env:OKTA_CLIENT_SECRET="your-okta-client-secret"
# Optional overrides:
# $env:DB_USERNAME="runloyal"
# $env:DB_PASSWORD="runloyal"
# $env:FRONTEND_URL="http://localhost:5173"
# $env:CORS_ALLOWED_ORIGINS="http://localhost:5173"
# $env:COOKIE_SECURE="false"
```

**Windows (Command Prompt / CMD):**
```cmd
set OKTA_ISSUER_URI=https://your-okta-domain.okta.com/oauth2/default
set OKTA_CLIENT_ID=your-okta-client-id
set OKTA_CLIENT_SECRET=your-okta-client-secret
rem Optional overrides:
rem set DB_USERNAME=runloyal
rem set DB_PASSWORD=runloyal
rem set FRONTEND_URL=http://localhost:5173
rem set CORS_ALLOWED_ORIGINS=http://localhost:5173
rem set COOKIE_SECURE=false
```

These commands only last for the current terminal session. To check what Compose will use: `docker compose config | grep OKTA` (Linux/macOS) or `docker compose config | findstr OKTA` (Windows). Never commit the client secret or put it in frontend code or `frontend/.env`.

### 3. Start the stack
```bash
cd backend
docker compose up --build
```
After changing any variable, restart the affected container (for example `docker compose up -d api-gateway`).

- **Eureka Registry:** `http://localhost:7658`
- **API Gateway:** `http://localhost:7657`
- **Aggregated OpenAPI / Swagger UI:** `http://localhost:7657/swagger-ui.html`
- **Zipkin Tracing UI:** `http://localhost:9411`

Container ports are `8761`/`8080`; Compose publishes them on host ports `7658`/`7657`. When running a service outside Docker, the defaults are `:8761` and `:8080`.

## Running Automated Tests

```bash
cd backend
mvn test
```

- Unit, integration, RBAC, tenant-isolation, validation, and multi-threaded concurrency tests run against in-memory H2.
- `PostgresBookingConcurrencyTest` starts PostgreSQL 16 via Testcontainers and verifies the production `pg_advisory_xact_lock` path and the `EXCLUDE USING GIST` constraint. It is skipped automatically when Docker is unavailable.

## Key Engineering Highlights
- **Zero-Trust Multi-Tenancy:** `api-gateway` strips `X-Tenant-Id`/`X-User-Id`/`X-User-Role`. Every microservice validates the Okta JWT and resolves `TenantPrincipal` server-side. Cross-tenant IDs return `404 Not Found`.
- **Authenticated service-to-service calls:** `/internal/**` endpoints require a valid JWT. Callers relay the end user's access token (`BearerTokenRelayInterceptor`), so catalog derives the tenant from the token (no `tenantId` parameter) and identity only resolves the token's own subject.
- **RBAC:** Service/staff/availability writes and booking cancellation require `TENANT_ADMIN` (`@PreAuthorize`); `STAFF` can view and create bookings.
- **Booking rules:** Bookings must start in the future (`SLOT_IN_PAST`); calendar range queries must have `from < to` and span at most 62 days. Breaks/unavailable windows must lie inside a working window and may not overlap each other.
- **Double-Booking Prevention:** Transaction-scoped `pg_advisory_xact_lock(hashtext(tenantId:staffId))` + server-side `AvailabilityRule` re-validation + PostgreSQL `btree_gist` `EXCLUDE USING GIST` constraint on `CONFIRMED` bookings + `Idempotency-Key` deduplication (serialized per key, so concurrent retries return the same booking; reusing a key for a different slot returns `409 IDEMPOTENCY_KEY_REUSED`).
- **SOLID & Design Patterns:** Open/Closed `AvailabilityRule` Specification chain, Strategy (`StaffBookingLockStrategy`), Factory (`BookingFactory`), Decorator (`ContextPropagatingTaskDecorator`), Adapter (`RemoteCatalogAdapter`), Transactional Outbox.
- **Production Multithreading:** Bounded `ThreadPoolTaskExecutor` pools (`availabilityIoExecutor`, `availabilityComputeExecutor`, `auditEventExecutor`) with `CallerRunsPolicy`, 30s graceful shutdown, and guaranteed `ThreadLocal` cleanup.
