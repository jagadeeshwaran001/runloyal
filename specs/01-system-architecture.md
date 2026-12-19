# 01 — System Architecture Specification

## 1. High-Level Microservices Topology

```mermaid
flowchart TB
    Browser["React + TypeScript Admin Portal<br/>(HttpOnly Session Cookie via BFF)"]
    Okta["Okta Identity Provider<br/>(OIDC / OAuth 2.0 PKCE + JWKS)"]

    subgraph Backend["Backend Docker Compose Network (runloyal-net)"]
        GW["api-gateway :8080 (host :7657)<br/>(BFF OAuth2 Login + TokenRelay + Rate Limit + Circuit Breaker)"]
        EUR["discovery-server :8761 (host :7658)<br/>(Netflix Eureka)"]

        TIS["tenant-identity-service :0<br/>(/api/me, internal tenant resolution)"]
        CSS["catalog-staff-service :0<br/>(/api/services, /api/staff, /availability)"]
        BKS["booking-service :0<br/>(/api/bookings, /available-staff)"]

        PG[("PostgreSQL 16 :5432<br/>tenant_db | catalog_db | booking_db")]
        ZK["Zipkin :9411<br/>(Distributed Tracing)"]
    end

    Browser <-->|"Session Cookie (RUNLOYAL_SESSION)"| GW
    GW <-->|"OIDC PKCE + JWKS"| Okta
    GW <-->|"Service Discovery"| EUR
    TIS <--> EUR
    CSS <--> EUR
    BKS <--> EUR

    GW -->|"/api/me (Bearer JWT)"| TIS
    GW -->|"/api/services/**, /api/staff/**"| CSS
    GW -->|"/api/bookings/**, /api/services/*/available-staff"| BKS

    BKS -->|"Parallel I/O (Resilience4j CB + RL)"| CSS
    BKS -->|"Tenant Timezone / Principal (Resilience4j CB + RL)"| TIS
    CSS -->|"Principal Resolution (Resilience4j CB + RL)"| TIS

    TIS --> PG
    CSS --> PG
    BKS --> PG
    GW -.->|"OTel Spans"| ZK
    TIS -.->|"OTel Spans"| ZK
    CSS -.->|"OTel Spans"| ZK
    BKS -.->|"OTel Spans"| ZK
```

---

## 2. Module & Service Responsibilities

### 2.1 `platform-common` (Shared Maven Library)
- `TenantPrincipal` (immutable record: `userId`, `tenantId`, `oktaSubject`, `email`, `role`, `timezone`).
- `TenantContextHolder` (`ThreadLocal<TenantPrincipal>`) + `ContextPropagatingTaskDecorator`.
- `JwtTenantFilter` (validates JWT via Spring Security OAuth2 Resource Server and resolves `TenantPrincipal`).
- `GlobalExceptionHandler` (`@RestControllerAdvice` producing RFC 7807 `ProblemDetail`).
- `CorrelationIdFilter` (propagates `X-Correlation-Id` in HTTP headers and SLF4J MDC).
- `TimeInterval` (immutable half-open `[start, end)` value object with overlap math).

### 2.2 `discovery-server` (Port `8761`, host `7658`)
- Spring Cloud Netflix Eureka Server (`@EnableEurekaServer`).
- Exposes `/actuator/health` for Docker Compose healthchecks.
- Dashboard available at `http://localhost:7658` (container `:8761`).

### 2.3 `api-gateway` (Port `8080`, host `7657`)
- Spring Cloud Gateway (WebFlux) with Eureka discovery (`lb://...`, LB cache TTL 5s).
- **Route Table:**
  - `/api/me` -> `lb://tenant-identity-service`
  - `/api/services/*/available-staff` -> `lb://booking-service` *(higher priority route before `/api/services/**`)*
  - `/api/services/**` -> `lb://catalog-staff-service`
  - `/api/staff/**` -> `lb://catalog-staff-service`
  - `/api/bookings/**` -> `lb://booking-service`
  - `/v3/api-docs/**`, `/swagger-ui/**` -> Aggregated OpenAPI docs for all 3 domain services
- **Security & Resilience Filters:**
  - BFF OAuth2 Login with Okta using PKCE (`S256`), storing the session in an `HttpOnly`, `SameSite=Lax` cookie (`RUNLOYAL_SESSION`), and relaying the access token downstream via `TokenRelay=`. Also accepts direct `Authorization: Bearer` JWTs for API clients.
  - Strips untrusted client headers (`X-Tenant-Id`, `X-User-Id`, `X-User-Role`) before routing.
  - Resilience4j `CircuitBreaker` on every `/api/**` route (fallback `/fallback/{service}` returning `503`), `GatewayRateLimiterFilter` (`429` with `Retry-After`), and GET `Retry` for transient `503`/`502`.
  - CORS configured for `${CORS_ALLOWED_ORIGINS:http://localhost:5173}` with `allowCredentials = true`.

### 2.4 `tenant-identity-service` (Random Port `0`, DB: `tenant_db`)
- Owns `tenants` and `users`.
- Public API: `GET /api/me` (returns current user + tenant info + timezone).
- Internal API: `GET /internal/users/by-subject/{oktaSubject}` (called by `catalog-staff-service` and `booking-service` with bounded in-memory cache: max 10k entries, 30s TTL, protected by Resilience4j CircuitBreaker + RateLimiter).

### 2.5 `catalog-staff-service` (Random Port `0`, DB: `catalog_db`)
- Owns `services`, `staff`, `service_staff`, `staff_availability`, `staff_availability_overrides`, and `outbox_events`.
- Public APIs: Services CRUD + keyset search, Staff CRUD + keyset search, Service-Staff assignments, Weekly Staff Availability CRUD, and Date-Specific Availability Overrides CRUD.
- Internal API: `GET /internal/catalog/availability-context?serviceId={id}&dayOfWeek={dow}&date={yyyy-MM-dd}` (returns service metadata, assigned active staff, and their effective working/break windows for that day in one optimized payload for `booking-service`).

### 2.6 `booking-service` (Random Port `0`, DB: `booking_db`)
- Owns `bookings`, `idempotency_records`, and `outbox_events`.
- Public APIs: `GET /api/services/{serviceId}/available-staff`, `GET /api/bookings`, `GET /api/bookings/search`, `POST /api/bookings`, `GET /api/bookings/{id}`, `POST /api/bookings/{id}/cancel`.
- Executes parallel fan-out via `availabilityIoExecutor` + `availabilityComputeExecutor` wrapped in Resilience4j CircuitBreaker + RateLimiter.

---

## 3. Standalone Backend Docker Compose (`backend/docker-compose.yml`)

- Runs the backend stack (`postgres`, `discovery-server`, `tenant-identity-service`, `catalog-staff-service`, `booking-service`, `api-gateway`, `zipkin`).
- PostgreSQL runs an init script (`backend/docker/postgres/init-databases.sql`) to create `tenant_db`, `catalog_db`, and `booking_db` and enable `btree_gist` on `booking_db`.
- Every Spring Boot service uses a **multi-stage Dockerfile** (Maven build stage -> `eclipse-temurin:21-jre-alpine` runtime stage, non-root user, `-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 -XX:+ExitOnOutOfMemoryError`, `/actuator/health` healthcheck).
- Startup order enforced via `depends_on` + `condition: service_healthy`.
- All backend configuration is read from `application.yml` via host environment variables (no backend `.env` file).
