# 00 — Engineering Constitution

This document defines the non-negotiable engineering principles, architectural invariants, and coding standards for the **RunLoyal Multi-Tenant Service, Staff Availability & Booking Platform**. All implementation code and tests MUST comply with this constitution.

---

## 1. Technology Baseline

| Layer | Technology |
| :--- | :--- |
| **Language / Runtime** | Java 21 (LTS) |
| **Backend Framework** | Spring Boot 3.4.x + Spring Cloud 2024.0.x |
| **Service Discovery** | Spring Cloud Netflix Eureka (`discovery-server`) |
| **API Gateway** | Spring Cloud Gateway (`api-gateway`) |
| **Database** | PostgreSQL 16 (isolated database per domain microservice) |
| **Migrations** | Flyway (versioned `V1__...`, `V2__...` per service) |
| **Resilience** | Resilience4j (Circuit Breaker, Rate Limiter, Retry, TimeLimiter) |
| **Observability** | Micrometer Tracing (OpenTelemetry bridge) + Zipkin (`:9411`) |
| **Auth** | Okta OIDC / OAuth 2.0 — BFF on `api-gateway` (`RUNLOYAL_SESSION` HttpOnly cookie + PKCE + `TokenRelay`) + JWT validation via JWKS on services |
| **Frontend** | React 18+ + TypeScript + Vite + Tailwind CSS + TanStack Query |
| **Containerization** | Multi-stage Dockerfiles + standalone `backend/docker-compose.yml` |
| **API Contract** | OpenAPI 3.1 (`specs/05-api-contracts.yaml`) + Springdoc Swagger UI |

---

## 2. SOLID Principles (Mandatory)

1. **Single Responsibility Principle (SRP)**
   - **Controllers** perform only HTTP request/response binding, Bean Validation (`@Valid`), and delegation to application services. Zero business logic in controllers.
   - **Application Services** orchestrate use cases, transactions, and ports.
   - **Domain Rules / Validators** encapsulate pure business rules (e.g., interval overlap, eligibility rules).
   - **Repositories / Adapters** handle persistence and external HTTP calls.
2. **Open/Closed Principle (OCP)**
   - Availability calculation MUST be implemented as a pluggable list of `AvailabilityRule` beans. Adding a new rule (e.g., holidays, buffer times) MUST NOT require modifying the core availability engine.
3. **Liskov Substitution Principle (LSP)**
   - All implementations of `AvailabilityRule`, `BookingLockPort`, and `OutboxPublisher` MUST honor immutable inputs and deterministic contracts without unexpected side effects.
4. **Interface Segregation Principle (ISP)**
   - Separate read/query ports from write/command ports (`ServiceQueryUseCase` vs `ServiceCommandUseCase`, `AvailabilityQueryPort` vs `BookingCommandPort`).
5. **Dependency Inversion Principle (DIP)**
   - Core domain and application services MUST depend on interfaces (ports) rather than concrete Feign clients, JPA repositories, or PostgreSQL lock utilities.

---

## 3. Mandatory Design Patterns

| Pattern | Where Applied | Purpose |
| :--- | :--- | :--- |
| **Specification / Chain of Responsibility** | `booking-service` Availability Engine | Composable, ordered `AvailabilityRule` evaluation |
| **Strategy** | `BookingLockPort` (`PostgresAdvisoryLockStrategy`), Calendar view slot generators | Swappable concurrency and scheduling strategies |
| **Factory** | `BookingFactory` | Centralize aggregate creation, UTC `endAt` derivation, and invariant checks |
| **Adapter (Anti-Corruption Layer)** | `CatalogServiceAdapter`, `TenantIdentityAdapter` | Decouple `booking-service` domain from external service DTOs |
| **Decorator** | `ContextPropagatingTaskDecorator` | Safely propagate `TenantContext`, `SecurityContext`, and `MDC` across threads |
| **Transactional Outbox** | `catalog-staff-service`, `booking-service` | Atomic persistence of domain state + integration events |

---

## 4. Production-Grade Multithreading Rules

1. **No Unbounded Thread Pools:** Never use `Executors.newCachedThreadPool()` or `ForkJoinPool.commonPool()` for blocking I/O or tenant-scoped work.
2. **Isolated Bounded Executors:** Every workload class uses a dedicated, named `ThreadPoolTaskExecutor` with explicit `corePoolSize`, `maxPoolSize`, `queueCapacity`, `CallerRunsPolicy`, and graceful shutdown (`waitForTasksToCompleteOnShutdown = true`, `awaitTerminationSeconds = 30`):
   - `availabilityIoExecutor`: Parallel inter-service I/O (`CompletableFuture.supplyAsync` + `.orTimeout(...)`).
   - `availabilityComputeExecutor`: Parallel staff eligibility evaluation.
   - `outboxRelayExecutor`: Scheduled transactional outbox relay.
   - `auditEventExecutor`: Post-commit (`AFTER_COMMIT`) async audit logging.
3. **Zero Cross-Tenant ThreadLocal Leaks:** All async executors MUST wrap tasks with `ContextPropagatingTaskDecorator`, which snapshots `TenantPrincipal`, `SecurityContext`, and `MDC` on the submitting thread, binds them on the worker thread, and **unconditionally clears them in a `finally` block**.
4. **Immutability:** Shared cross-thread data structures (`TenantPrincipal`, `TimeInterval`, `AvailabilitySnapshot`, `RuleResult`) MUST be immutable Java `record` types.
5. **Minimal Lock Scope:** Never hold a database lock while making external HTTP calls.

---

## 5. Non-Negotiable Security & Quality Invariants

- **Never trust `tenantId` from the client.** `api-gateway` strips `X-Tenant-*` / `X-User-*` headers; every microservice resolves `tenantId` server-side from the validated Okta JWT.
- **No secrets in Git.** Okta client IDs, secrets, issuer URLs, and DB passwords live only in host environment variables consumed by `application.yml` (no backend `.env` file).
- **Structured Error Handling:** All services return RFC 7807 `ProblemDetail` JSON with `timestamp`, `correlationId`, `code`, `detail`, and field-level validation errors.
- **Separate Documentation:** Maintain root `README.md`, `backend/README.md`, `frontend/README.md`, `docs/architecture.md`, and `AI_USAGE.md`.
