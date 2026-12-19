# 02 — Security & Multi-Tenancy Specification

## 1. Authentication (Okta OIDC / OAuth 2.0 via BFF)

- **No Custom Password Auth:** All user authentication is delegated to Okta (Authorization Code Flow with PKCE `S256` handled by `api-gateway` as a Backend-for-Frontend).
- **HttpOnly Session Cookie (Browser):** `api-gateway` stores the OAuth2 session server-side and issues an `HttpOnly`, `SameSite=Lax` cookie (`RUNLOYAL_SESSION`; `Secure` configurable via `COOKIE_SECURE`). No access tokens are stored in browser `localStorage` or `sessionStorage`. `TokenRelay=` attaches the user's `Authorization: Bearer <token>` header to downstream microservice requests.
- **JWT Validation:**
  - Configured via `spring.security.oauth2.resourceserver.jwt.issuer-uri` (`${OKTA_ISSUER_URI}`).
  - Both `api-gateway` (for direct API clients) and every downstream microservice validate the Bearer token signature, expiration (`exp`), and issuer (`iss`).
- **Unauthenticated Requests:** Any request to `/api/**` without a valid session cookie or Bearer token MUST return `401 Unauthorized`.

---

## 2. Server-Side Tenant Isolation (Zero-Trust)

### Resolution Flow
1. Browser sends the `RUNLOYAL_SESSION` `HttpOnly` cookie (`credentials: 'include'`) to `api-gateway` (or a direct API client sends `Authorization: Bearer <okta_access_token>`).
2. `api-gateway` strips any spoofed `X-Tenant-Id`, `X-User-Id`, `X-User-Role` headers, relays the Bearer token via `TokenRelay=`, and forwards the request.
3. Downstream service validates JWT, extracts `sub` (Okta subject), and resolves `TenantPrincipal(userId, tenantId, oktaSubject, email, role, timezone)` via `tenant-identity-service` (backed by `users` + `tenants` tables).
4. If the `sub` is not mapped to an `ACTIVE` user in `users`, return `403 Forbidden`.
5. `TenantPrincipal` is bound to `TenantContextHolder` for the request lifecycle and unconditionally cleared in a `finally` block.

### Isolation Rules
- **Repository Enforcement:** Every query in `catalog-staff-service` and `booking-service` MUST include `WHERE tenant_id = :tenantId`.
- **Cross-Tenant Access:** Attempting to read, update, delete, assign, or book a resource ID belonging to another tenant MUST return `404 Not Found` (never `200`, never leaking whether the ID exists in another tenant).
- **Request Payload Safety:** DTOs MUST NOT accept `tenantId`. If a client injects `tenantId` in JSON or query params, it is ignored (or rejected via unknown-property handling).

---

## 3. Role-Based Access Control (RBAC)

| Capability | `TENANT_ADMIN` | `STAFF` |
| :--- | :---: | :---: |
| `GET /api/me` | Allow | Allow |
| `GET /api/services/**`, `GET /api/staff/**` | Allow | Allow |
| Create / Update / Delete Services | Allow | Deny (`403`) |
| Create / Update Staff & Assignments | Allow | Deny (`403`) |
| Create / Delete Staff Availability & Date Overrides | Allow | Deny (`403`) |
| `GET /api/services/{id}/available-staff` | Allow | Allow |
| `GET /api/bookings/**` | Allow | Allow |
| `POST /api/bookings` | Allow | Allow |
| `POST /api/bookings/{id}/cancel` | Allow | Deny (`403`) |

---

## 4. Seeded Test Tenants (Isolation Proof)

| Tenant | Timezone | Example Admin User | Seeded Services & Staff |
| :--- | :--- | :--- | :--- |
| **Happy Paws** | `America/New_York` | `admin@happypaws.test` | Full Grooming (90m, $85), Bath & Dry (45m, $45); 3 staff (Alice, Bob, Charlie) |
| **Paws & Play** | `America/Los_Angeles` | `admin@pawsplay.test` | Dog Training (60m, $75), Nail Trim (30m, $25); 2 staff (Diana, Evan) |

### Local Dev / Automated Testing Auth Support
- **Production / Default Profile (`default`):** Strict Okta JWKS validation (`OKTA_ISSUER_URI` required).
- **Automated Tests (`test` profile):** Spring Security `SecurityMockMvcRequestPostProcessors.jwt()` with `sub` matching seeded Tenant A / Tenant B users—zero external network calls required to run `mvn test`.
