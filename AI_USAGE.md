# AI Usage Disclosure

## Tools Used
- **Cursor AI Assistant** — Used to accelerate Spec-Driven Development (SDD), Spring Cloud microservices scaffolding, Flyway migrations, React + TypeScript UI components, and automated tests.

## Workflow & Major Delegated Tasks
1. **Spec-Driven Development (`specs/00`–`08`):** Co-authored architectural, security, domain, data/transaction, OpenAPI 3.1, frontend UX, and testing specifications before writing implementation code.
2. **Backend Microservices:** Generated Maven multi-module structure (`platform-common`, `discovery-server`, `api-gateway`, `tenant-identity-service`, `catalog-staff-service`, `booking-service`), Flyway migrations, SOLID `AvailabilityRule` chain, bounded multithreaded executors with `ContextPropagatingTaskDecorator`, and multi-stage Dockerfiles + `backend/docker-compose.yml`.
3. **Frontend Admin Portal:** Generated React + TypeScript + Tailwind + TanStack Query + Okta SPA components aligned with `specs/05-api-contracts.yaml`.
4. **Automated Testing:** Generated unit, integration, RBAC, tenant-isolation, and 10-thread concurrent booking stress tests.

## Engineering Review & Verification Decisions
- Enforced zero-trust header stripping at `api-gateway` and independent JWT validation per microservice.
- Separated PostgreSQL-specific `btree_gist` exclusion constraint into `db/migration/postgres/` so production Postgres enforces DB-level overlap exclusion while fast H2 integration tests still run deterministically.
- Verified all 6 backend Maven modules with `mvn test` and frontend TypeScript/Vite build with `npm run build`.
- Confirmed no secrets, API keys, or Okta credentials are committed (only `.env.example` templates).
