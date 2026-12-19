import json, urllib.request, urllib.error, threading, uuid, subprocess, time, sys
import jwt as pyjwt
from cryptography.hazmat.primitives.asymmetric import rsa

GW = "http://localhost:18080"
OIDC = "http://localhost:19000"
A_T = "11111111-1111-1111-1111-111111111111"
B_T = "22222222-2222-2222-2222-222222222222"
A_GROOM = "11111111-1000-0000-0000-000000000001"
A_BATH = "11111111-1000-0000-0000-000000000002"
A_ALICE = "11111111-2000-0000-0000-000000000001"
A_BOB = "11111111-2000-0000-0000-000000000002"
A_CHARLIE = "11111111-2000-0000-0000-000000000003"
A_BOOKING = "11111111-4000-0000-0000-000000000001"
B_TRAIN = "22222222-1000-0000-0000-000000000001"
B_NAIL = "22222222-1000-0000-0000-000000000002"
B_DIANA = "22222222-2000-0000-0000-000000000001"
B_EVAN = "22222222-2000-0000-0000-000000000002"
B_BOOKING = "22222222-4000-0000-0000-000000000001"

results = []


def token(sub):
    return json.load(urllib.request.urlopen(f"{OIDC}/mint/{sub}"))["token"]


TOK = {k: token(v) for k, v in {"A": "okta|happypaws-admin", "AS": "okta|happypaws-staff",
                                "B": "okta|pawsplay-admin", "X": "okta|nobody"}.items()}


def req(method, path, tok="A", body=None, headers=None, base=GW):
    h = {"Content-Type": "application/json"}
    if tok:
        h["Authorization"] = "Bearer " + (TOK[tok] if tok in TOK else tok)
    h.update(headers or {})
    data = json.dumps(body).encode() if isinstance(body, (dict, list)) else (body.encode() if body else None)
    r = urllib.request.Request(base + path, data=data, method=method, headers=h)
    try:
        resp = urllib.request.urlopen(r, timeout=30)
        code, raw = resp.status, resp.read()
    except urllib.error.HTTPError as e:
        code, raw = e.code, e.read()
    try:
        return code, json.loads(raw) if raw else None
    except Exception:
        return code, raw.decode(errors="replace")[:200]


def check(tid, area, desc, ok, detail=""):
    results.append((tid, area, desc, "PASS" if ok else "FAIL", detail))
    print(("PASS " if ok else "FAIL ") + tid + " " + desc + ("  -- " + str(detail) if not ok or detail else ""))


def avail(svc, start, tok="A"):
    c, b = req("GET", f"/api/services/{svc}/available-staff?startAt={start}", tok)
    return c, ([s["id"] for s in b] if c == 200 else b)


def book(svc, staff, start, tok="A", **kw):
    body = {"serviceId": svc, "staffId": staff, "startAt": start, "customerName": kw.pop("customer", "QA Tester"),
            "petName": "Rex"}
    body.update(kw.pop("extra", {}))
    return req("POST", "/api/bookings", tok, body, headers=kw.pop("headers", None))


def psql(db, sql):
    return subprocess.run(["docker", "exec", "rl-test-pg", "psql", "-U", "runloyal", "-d", db, "-tAc", sql],
                          capture_output=True, text=True)


# ---------------- AUTH ----------------
c, _ = req("GET", "/api/services", tok=None)
check("AUTH-01", "Auth", "Unauthenticated API request rejected at gateway (401)", c == 401, c)
other = rsa.generate_private_key(public_exponent=65537, key_size=2048)
forged = pyjwt.encode({"iss": OIDC + "/oauth2/default", "sub": "okta|happypaws-admin", "exp": int(time.time()) + 600},
                      other, algorithm="RS256", headers={"kid": "test-kid"})
c, _ = req("GET", "/api/services", tok=forged)
check("AUTH-02", "Auth", "Token signed by unknown key rejected (401)", c == 401, c)
c, _ = req("GET", "/api/services", tok="eyJhbGciOiJub25lIn0.eyJzdWIiOiJva3RhfGhhcHB5cGF3cy1hZG1pbiJ9.")
check("AUTH-03", "Auth", "alg=none token rejected (401)", c == 401, c)
c, me = req("GET", "/api/me", "A")
check("AUTH-04", "Auth", "GET /api/me resolves tenant/role server-side for Happy Paws admin",
      c == 200 and me.get("tenantId") == A_T and me.get("role") == "TENANT_ADMIN", me)
c, me = req("GET", "/api/me", "B")
check("AUTH-05", "Auth", "GET /api/me resolves Paws & Play admin + America/Los_Angeles",
      c == 200 and me.get("tenantId") == B_T and me.get("timezone") == "America/Los_Angeles", me)
c, _ = req("GET", "/api/me", "X")
check("AUTH-06", "Auth", "Valid token for unprovisioned Okta subject -> 403", c == 403, c)
c, me = req("GET", "/api/me", "A", headers={"X-Tenant-Id": B_T, "X-User-Role": "TENANT_ADMIN"})
check("AUTH-07", "Auth", "Spoofed X-Tenant-Id header ignored", c == 200 and me["tenantId"] == A_T, me.get("tenantId"))
c, me = req("GET", "/api/me", "AS")
check("AUTH-08", "Auth", "STAFF role user resolves with role STAFF", c == 200 and me["role"] == "STAFF", me)
c, _ = req("POST", "/api/services", "AS", {"name": "X", "category": "G", "durationMinutes": 30, "price": 1, "status": "ACTIVE"})
check("AUTH-09", "Auth", "STAFF role cannot create service (403)", c == 403, c)
c, _ = req("POST", "/api/staff", "AS", {"name": "X", "status": "ACTIVE"})
check("AUTH-10", "Auth", "STAFF role cannot create staff (403)", c == 403, c)
c, _ = req("POST", f"/api/staff/{A_ALICE}/availability", "AS", {"dayOfWeek": 6, "startTime": "09:00", "endTime": "10:00", "type": "WORKING"})
check("AUTH-11", "Auth", "STAFF role cannot edit availability (403)", c == 403, c)

# Direct service access (bypass gateway)
apps = json.load(urllib.request.urlopen(urllib.request.Request("http://localhost:18761/eureka/apps", headers={"Accept": "application/json"})))
ports = {a["name"]: a["instance"][0]["port"]["$"] for a in apps["applications"]["application"]}
BK = f"http://localhost:{ports['BOOKING-SERVICE']}"
CT = f"http://localhost:{ports['CATALOG-STAFF-SERVICE']}"
ID = f"http://localhost:{ports['TENANT-IDENTITY-SERVICE']}"
c, _ = req("GET", "/api/bookings?from=2026-12-20T00:00:00Z&to=2026-12-28T00:00:00Z", tok=None, base=BK)
check("AUTH-12", "Auth", "Direct call to booking-service (bypassing gateway) without token -> 401", c == 401, c)
c, b = req("GET", f"/internal/catalog/availability-context?tenantId={B_T}&serviceId={B_TRAIN}&dayOfWeek=1", tok=None, base=CT)
check("AUTH-13", "Auth", "Internal catalog endpoint requires service auth (no tenantId-param data leak)", c in (401, 403),
      f"HTTP {c}; leaked: {str(b)[:120]}")
c, b = req("GET", "/internal/users/by-subject/okta%7Cpawsplay-admin", tok=None, base=ID)
check("AUTH-14", "Auth", "Internal identity endpoint requires service auth", c in (401, 403), f"HTTP {c}; leaked: {str(b)[:120]}")
c, _ = req("GET", "/internal/catalog/availability-context?tenantId=x&serviceId=y&dayOfWeek=1", tok=None)
check("AUTH-15", "Auth", "/internal/** not routed via public gateway", c in (401, 404), c)

# ---------------- TENANT ISOLATION ----------------
c, sv = req("GET", "/api/services", "A")
check("TEN-01", "Tenancy", "Tenant A service list contains only tenant A",
      c == 200 and all(s["tenantId"] == A_T for s in sv) and len(sv) >= 2, [s["name"] for s in sv])
c, sv = req("GET", "/api/services", "B")
check("TEN-02", "Tenancy", "Tenant B service list contains only tenant B",
      c == 200 and all(s["tenantId"] == B_T for s in sv), [s["name"] for s in sv])
c, st = req("GET", "/api/staff", "A")
check("TEN-03", "Tenancy", "Tenant A staff list = 3 Happy Paws staff only",
      c == 200 and {s["id"] for s in st} == {A_ALICE, A_BOB, A_CHARLIE}, len(st) if c == 200 else st)
for tid, path in [("TEN-04", f"/api/services/{B_TRAIN}"), ("TEN-05", f"/api/staff/{B_DIANA}"),
                  ("TEN-06", f"/api/bookings/{B_BOOKING}"), ("TEN-07", f"/api/staff/{B_DIANA}/availability"),
                  ("TEN-08", f"/api/services/{B_TRAIN}/available-staff?startAt=2026-12-21T18:00:00Z")]:
    c, b = req("GET", path, "A")
    check(tid, "Tenancy", f"A reads B resource GET {path.split('?')[0]} -> 404/403 w/o data", c in (403, 404) and "Diana" not in str(b), c)
c, _ = req("PUT", f"/api/services/{B_TRAIN}", "A", {"name": "HACKED", "category": "x", "durationMinutes": 5, "price": 0, "status": "ACTIVE"})
_, bsv = req("GET", f"/api/services/{B_TRAIN}", "B")
check("TEN-09", "Tenancy", "A cannot update B service (404) and B data unchanged", c in (403, 404) and bsv["name"] == "Dog Training", c)
c, _ = req("DELETE", f"/api/services/{B_TRAIN}", "A")
_, bsv = req("GET", f"/api/services/{B_TRAIN}", "B")
check("TEN-10", "Tenancy", "A cannot delete/deactivate B service", c in (403, 404) and bsv["status"] == "ACTIVE", c)
c, _ = req("PUT", f"/api/staff/{B_DIANA}", "A", {"name": "HACKED", "status": "INACTIVE"})
_, bst = req("GET", f"/api/staff/{B_DIANA}", "B")
check("TEN-11", "Tenancy", "A cannot update B staff", c in (403, 404) and bst["status"] == "ACTIVE", c)
c, _ = req("POST", f"/api/staff/{B_DIANA}/availability", "A", {"dayOfWeek": 6, "startTime": "09:00", "endTime": "10:00", "type": "WORKING"})
check("TEN-12", "Tenancy", "A cannot add availability to B staff", c in (403, 404), c)
c, _ = req("POST", f"/api/services/{A_GROOM}/staff/{B_DIANA}", "A")
check("TEN-13", "Tenancy", "A cannot assign B staff to A service", c in (403, 404), c)
c, _ = req("POST", f"/api/services/{B_TRAIN}/staff/{A_ALICE}", "A")
check("TEN-14", "Tenancy", "A cannot assign A staff to B service", c in (403, 404), c)
c, _ = req("DELETE", f"/api/services/{B_TRAIN}/staff/{B_DIANA}", "A")
_, bsv = req("GET", f"/api/services/{B_TRAIN}", "B")
check("TEN-15", "Tenancy", "A cannot remove B assignment", c in (403, 404) and B_DIANA in str(bsv), c)
c, _ = book(B_TRAIN, B_DIANA, "2026-12-21T20:00:00Z", "A")
check("TEN-16", "Tenancy", "A cannot book against B service+staff", c in (403, 404), c)
c, _ = book(A_GROOM, B_DIANA, "2026-12-21T19:00:00Z", "A")
check("TEN-17", "Tenancy", "A cannot book B staff on A service", c in (403, 404, 409), c)
c, _ = req("POST", f"/api/bookings/{B_BOOKING}/cancel", "A")
_, bb = req("GET", f"/api/bookings/{B_BOOKING}", "B")
check("TEN-18", "Tenancy", "A cannot cancel B booking", c in (403, 404) and bb["status"] == "CONFIRMED", c)
c, bl = req("GET", "/api/bookings?from=2026-12-20T00:00:00Z&to=2026-12-28T00:00:00Z", "A")
check("TEN-19", "Tenancy", "A calendar bookings exclude B bookings", c == 200 and all(x["tenantId"] == A_T for x in bl) and B_BOOKING not in str(bl), len(bl) if c == 200 else bl)
c, sv = req("POST", "/api/services", "A", {"name": "Tenant Spoof", "category": "Grooming", "durationMinutes": 30, "price": 10, "status": "ACTIVE", "tenantId": B_T})
check("TEN-20", "Tenancy", "tenantId in request body ignored (created under caller tenant)", c == 201 and sv["tenantId"] == A_T, sv)
spoof_svc = sv["id"] if c == 201 else None
c, b = req("GET", f"/api/services/{spoof_svc}", "B")
check("TEN-21", "Tenancy", "Newly created A service invisible to B", c in (403, 404), c)

# ---------------- SERVICES CRUD ----------------
c, s = req("POST", "/api/services", "A", {"name": "QA Spa", "description": "d", "category": "Spa", "durationMinutes": 60, "price": 50.5, "status": "ACTIVE"})
check("SVC-01", "Services", "Create service -> 201 with all fields", c == 201 and s["durationMinutes"] == 60 and float(s["price"]) == 50.5 and s["status"] == "ACTIVE", s)
qa_svc = s["id"]
for tid, bad, label in [("SVC-02", {"category": "x", "durationMinutes": 30, "price": 1, "status": "ACTIVE"}, "missing name"),
                        ("SVC-03", {"name": "x", "durationMinutes": 30, "price": 1, "status": "ACTIVE"}, "missing category"),
                        ("SVC-04", {"name": "x", "category": "x", "durationMinutes": 0, "price": 1, "status": "ACTIVE"}, "duration 0"),
                        ("SVC-05", {"name": "x", "category": "x", "durationMinutes": -10, "price": 1, "status": "ACTIVE"}, "negative duration"),
                        ("SVC-06", {"name": "x", "category": "x", "durationMinutes": 30, "price": -1, "status": "ACTIVE"}, "negative price"),
                        ("SVC-07", {"name": "x", "category": "x", "durationMinutes": 30, "price": 1}, "missing status"),
                        ("SVC-08", {"name": "x", "category": "x", "durationMinutes": 30, "price": 1, "status": "BOGUS"}, "invalid status enum"),
                        ("SVC-09", {"name": "x", "category": "x", "price": 1, "status": "ACTIVE"}, "missing durationMinutes"),
                        ("SVC-10", "{not json", "malformed JSON")]:
    c, b = req("POST", "/api/services", "A", bad)
    check(tid, "Services", f"Reject invalid service ({label}) with 400", c == 400, f"HTTP {c}")
c, s = req("PUT", f"/api/services/{qa_svc}", "A", {"name": "QA Spa 2", "category": "Spa", "durationMinutes": 75, "price": 60, "status": "ACTIVE"})
check("SVC-11", "Services", "Update service -> 200 and persisted", c == 200 and s["name"] == "QA Spa 2" and s["durationMinutes"] == 75, s)
c, _ = req("DELETE", f"/api/services/{qa_svc}", "A")
_, s = req("GET", f"/api/services/{qa_svc}", "A")
check("SVC-12", "Services", "DELETE deactivates service (204, status INACTIVE)", c == 204 and s["status"] == "INACTIVE", (c, s.get("status")))
c, _ = req("GET", f"/api/services/{uuid.uuid4()}", "A")
check("SVC-13", "Services", "Unknown service id -> 404", c == 404, c)
c, _ = req("GET", "/api/services/not-a-uuid", "A")
check("SVC-14", "Services", "Malformed UUID path -> 400", c == 400, c)
_, s = req("GET", f"/api/services/{A_GROOM}", "A")
check("SVC-15", "Services", "Service detail exposes assigned staff", A_ALICE in json.dumps(s) and A_BOB in json.dumps(s), s)

# ---------------- STAFF CRUD / ASSIGNMENT / AVAILABILITY ----------------
c, st = req("POST", "/api/staff", "A", {"name": "QA Groomer", "email": "qa@happypaws.test", "status": "ACTIVE"})
check("STF-01", "Staff", "Create staff -> 201", c == 201 and st["status"] == "ACTIVE", st)
qa_staff = st["id"]
c, _ = req("POST", "/api/staff", "A", {"name": "", "status": "ACTIVE"})
check("STF-02", "Staff", "Reject blank staff name (400)", c == 400, c)
c, _ = req("POST", "/api/staff", "A", {"name": "X", "email": "not-an-email", "status": "ACTIVE"})
check("STF-03", "Staff", "Reject invalid email (400)", c == 400, c)
c, st = req("PUT", f"/api/staff/{qa_staff}", "A", {"name": "QA Groomer 2", "email": "qa@happypaws.test", "status": "INACTIVE"})
check("STF-04", "Staff", "Edit + deactivate staff", c == 200 and st["status"] == "INACTIVE" and st["name"] == "QA Groomer 2", st)
c, st = req("PUT", f"/api/staff/{qa_staff}", "A", {"name": "QA Groomer 2", "email": "qa@happypaws.test", "status": "ACTIVE"})
check("STF-05", "Staff", "Re-activate staff", c == 200 and st["status"] == "ACTIVE", st)
c, _ = req("POST", f"/api/services/{A_BATH}/staff/{qa_staff}", "A")
_, st = req("GET", f"/api/staff/{qa_staff}", "A")
check("STF-06", "Staff", "Assign service to staff (204) visible on staff profile", c in (200, 201, 204) and A_BATH in json.dumps(st), (c, st))
c, _ = req("POST", f"/api/services/{A_BATH}/staff/{qa_staff}", "A")
check("STF-07", "Staff", "Re-assign same service is idempotent (no 500)", c in (200, 201, 204, 409), c)
c, w = req("POST", f"/api/staff/{qa_staff}/availability", "A", {"dayOfWeek": 6, "startTime": "09:00", "endTime": "17:00", "type": "WORKING"})
check("STF-08", "Availability", "Add weekly working window -> 201", c == 201, (c, w))
c, _ = req("POST", f"/api/staff/{qa_staff}/availability", "A", {"dayOfWeek": 6, "startTime": "16:00", "endTime": "19:00", "type": "WORKING"})
check("STF-09", "Availability", "Overlapping working window same day rejected (409)", c == 409, c)
c, _ = req("POST", f"/api/staff/{qa_staff}/availability", "A", {"dayOfWeek": 6, "startTime": "17:00", "endTime": "19:00", "type": "WORKING"})
check("STF-10", "Availability", "Touching (non-overlapping) second window same day accepted", c == 201, c)
c, _ = req("POST", f"/api/staff/{qa_staff}/availability", "A", {"dayOfWeek": 6, "startTime": "12:00", "endTime": "12:30", "type": "BREAK"})
check("STF-11", "Availability", "Break inside working window accepted", c == 201, c)
c, _ = req("POST", f"/api/staff/{qa_staff}/availability", "A", {"dayOfWeek": 6, "startTime": "12:15", "endTime": "12:45", "type": "BREAK"})
check("STF-12", "Availability", "Overlapping break rejected (409)", c == 409, c)
c, _ = req("POST", f"/api/staff/{qa_staff}/availability", "A", {"dayOfWeek": 6, "startTime": "10:00", "endTime": "09:00", "type": "WORKING"})
check("STF-13", "Availability", "start >= end rejected (400)", c == 400, c)
c, _ = req("POST", f"/api/staff/{qa_staff}/availability", "A", {"dayOfWeek": 8, "startTime": "09:00", "endTime": "10:00", "type": "WORKING"})
check("STF-14", "Availability", "dayOfWeek out of range rejected (400)", c == 400, c)
c, ws = req("GET", f"/api/staff/{qa_staff}/availability", "A")
check("STF-15", "Availability", "GET staff availability returns the windows", c == 200 and len(ws) == 3, ws)
c, _ = req("DELETE", f"/api/services/{A_BATH}/staff/{qa_staff}", "A")
_, st = req("GET", f"/api/staff/{qa_staff}", "A")
check("STF-16", "Staff", "Unassign service (204)", c in (200, 204) and A_BATH not in json.dumps(st), c)

# ---------------- AVAILABILITY CALCULATION (Happy Paws, NY = UTC-5, Mon 2026-12-21) ----------------
# Alice Mon 09-18 break 13-14, seeded booking 10:30-12:00 ; Bob Mon 09-17 ; Full Grooming = 90 min
c, ids = avail(A_GROOM, "2026-12-21T14:00:00Z")
check("CAL-01", "Availability", "09:00 slot: Alice (touches 10:30 booking boundary) + Bob eligible", c == 200 and set(ids) == {A_ALICE, A_BOB}, ids)
c, ids = avail(A_GROOM, "2026-12-21T16:00:00Z")
check("CAL-02", "Availability", "11:00 slot overlapping Alice's booking: Alice excluded, Bob returned", c == 200 and set(ids) == {A_BOB}, ids)
c, ids = avail(A_GROOM, "2026-12-21T15:00:00Z")
check("CAL-03", "Availability", "10:00 slot (partial overlap of 10:30 booking) excludes Alice", c == 200 and A_ALICE not in ids, ids)
c, ids = avail(A_GROOM, "2026-12-21T17:00:00Z")
check("CAL-04", "Availability", "12:00-13:30 slot (starts at booking end, crosses break) excludes Alice", c == 200 and A_ALICE not in ids and A_BOB in ids, ids)
c, ids = avail(A_GROOM, "2026-12-21T19:00:00Z")
check("CAL-05", "Availability", "14:00 slot (starts at break end) Alice eligible", c == 200 and A_ALICE in ids, ids)
c, ids = avail(A_GROOM, "2026-12-21T21:30:00Z")
check("CAL-06", "Availability", "16:30-18:00 fits Alice exactly; Bob (ends 17:00) excluded", c == 200 and set(ids) == {A_ALICE}, ids)
c, ids = avail(A_GROOM, "2026-12-21T21:45:00Z")
check("CAL-07", "Availability", "16:45 slot exceeds all working hours -> none", c == 200 and ids == [], ids)
c, ids = avail(A_GROOM, "2026-12-21T13:30:00Z")
check("CAL-08", "Availability", "08:30 slot before working start -> none", c == 200 and ids == [], ids)
c, ids = avail(A_GROOM, "2026-12-23T15:00:00Z")
check("CAL-09", "Availability", "Wednesday: Alice OFF excluded, Bob (works Wed) returned", c == 200 and set(ids) == {A_BOB}, ids)
c, ids = avail(A_BATH, "2026-12-21T19:00:00Z")
check("CAL-10", "Availability", "Bath & Dry 14:00: only assigned staff (Alice, Charlie), never Bob", c == 200 and set(ids) == {A_ALICE, A_CHARLIE}, ids)
# inactive staff
req("PUT", f"/api/staff/{A_BOB}", "A", {"name": "Bob Carter", "email": "bob@happypaws.test", "status": "INACTIVE"})
c, ids = avail(A_GROOM, "2026-12-21T14:00:00Z")
check("CAL-11", "Availability", "Inactive staff never returned", c == 200 and A_BOB not in ids, ids)
c, b = book(A_GROOM, A_BOB, "2026-12-21T14:00:00Z")
check("CAL-12", "Booking", "Inactive staff cannot be booked (409)", c == 409, (c, b))
req("PUT", f"/api/staff/{A_BOB}", "A", {"name": "Bob Carter", "email": "bob@happypaws.test", "status": "ACTIVE"})
# duration change
req("PUT", f"/api/services/{A_GROOM}", "A", {"name": "Full Grooming", "description": "Bath, blow dry, haircut, nail trim, and ear cleaning", "category": "Grooming", "durationMinutes": 120, "price": 85, "status": "ACTIVE"})
c, ids = avail(A_GROOM, "2026-12-21T21:30:00Z")
check("CAL-13", "Availability", "Duration change 90->120 affects availability (16:30 no longer fits Alice)", c == 200 and A_ALICE not in ids, ids)
req("PUT", f"/api/services/{A_GROOM}", "A", {"name": "Full Grooming", "description": "Bath, blow dry, haircut, nail trim, and ear cleaning", "category": "Grooming", "durationMinutes": 90, "price": 85, "status": "ACTIVE"})
# inactive service
req("PUT", f"/api/services/{A_BATH}", "A", {"name": "Bath & Dry", "description": "Gentle shampoo bath and fluff blow dry", "category": "Grooming", "durationMinutes": 45, "price": 45, "status": "INACTIVE"})
c, ids = avail(A_BATH, "2026-12-21T15:00:00Z")
check("CAL-14", "Availability", "Inactive service returns no eligible staff", c == 200 and ids == [], ids)
c, b = book(A_BATH, A_CHARLIE, "2026-12-21T15:00:00Z")
check("CAL-15", "Booking", "Inactive service cannot be newly booked (409)", c == 409, (c, b))
req("PUT", f"/api/services/{A_BATH}", "A", {"name": "Bath & Dry", "description": "Gentle shampoo bath and fluff blow dry", "category": "Grooming", "durationMinutes": 45, "price": 45, "status": "ACTIVE"})
# timezone tenant B (LA = UTC-8). Diana Mon 09-17 LA => 17:00Z..01:00Z(+1). Seeded booking 18:00-19:00Z
c, ids = avail(B_TRAIN, "2026-12-21T17:00:00Z", "B")
check("CAL-16", "Timezone", "LA tenant: 09:00 LA (17:00Z) Diana eligible", c == 200 and ids == [B_DIANA], ids)
c, ids = avail(B_TRAIN, "2026-12-21T16:00:00Z", "B")
check("CAL-17", "Timezone", "LA tenant: 08:00 LA (16:00Z) none (before hours in tenant tz)", c == 200 and ids == [], ids)
c, ids = avail(B_TRAIN, "2026-12-21T18:30:00Z", "B")
check("CAL-18", "Timezone", "LA tenant: overlapping seeded booking excluded", c == 200 and ids == [], ids)
c, ids = avail(B_TRAIN, "2026-12-22T00:00:00Z", "B")
check("CAL-19", "Timezone", "LA tenant: 16:00 LA Monday = Tuesday 00:00Z still Monday rules -> Diana eligible", c == 200 and ids == [B_DIANA], ids)
c, ids = avail(A_GROOM, "2026-12-21T19:30:00%2B05:30")
check("CAL-20", "Timezone", "Offset-form startAt accepted (explicit timezone)", c == 200, (c, ids))
c, b = req("GET", f"/api/services/{A_GROOM}/available-staff?startAt=2026-12-21T09:00:00", "A")
check("CAL-21", "Validation", "startAt without offset rejected with 400 (not 500)", c == 400, f"HTTP {c}")
c, b = req("GET", f"/api/services/{A_GROOM}/available-staff", "A")
check("CAL-22", "Validation", "Missing startAt parameter -> 400 (not 500)", c == 400, f"HTTP {c}")
c, b = avail(str(uuid.uuid4()), "2026-12-21T14:00:00Z")
check("CAL-23", "Availability", "Unknown service -> 404", c == 404, c)

# ---------------- BOOKING ----------------
c, bk = book(A_GROOM, A_BOB, "2026-12-21T14:00:00Z", customer="Alpha")
check("BKG-01", "Booking", "Create booking from available slot -> 201 CONFIRMED", c == 201 and bk["status"] == "CONFIRMED", bk)
bob_bk = bk.get("id")
check("BKG-02", "Booking", "endAt derived = startAt + 90 min", bk.get("endAt", "").startswith("2026-12-21T15:30"), bk.get("endAt"))
check("BKG-03", "Booking", "tenantId server-controlled", bk.get("tenantId") == A_T, bk.get("tenantId"))
c, bl = req("GET", "/api/bookings?from=2026-12-21T00:00:00Z&to=2026-12-22T00:00:00Z", "A")
check("BKG-04", "Booking", "New booking appears in calendar feed", c == 200 and bob_bk in [x["id"] for x in bl], c)
c, ids = avail(A_GROOM, "2026-12-21T14:00:00Z")
check("BKG-05", "Booking", "Booked slot immediately blocked (Bob no longer offered)", c == 200 and A_BOB not in ids, ids)
c, b = book(A_GROOM, A_BOB, "2026-12-21T14:30:00Z")
check("BKG-06", "Booking", "Overlapping booking for same staff rejected (409)", c == 409, (c, b))
c, b = book(A_GROOM, A_BOB, "2026-12-21T15:30:00Z", customer="Touch")
check("BKG-07", "Booking", "Back-to-back booking at boundary (15:30Z) allowed", c == 201, (c, b))
c, b = book(A_GROOM, A_CHARLIE, "2026-12-21T19:00:00Z")
check("BKG-08", "Booking", "Staff not assigned to service rejected", c in (400, 409, 422), (c, b))
c, b = book(A_GROOM, A_ALICE, "2026-12-21T22:00:00Z")
check("BKG-09", "Booking", "Booking beyond working window rejected", c == 409, (c, b))
c, b = book(A_GROOM, A_ALICE, "2026-12-21T17:30:00Z")
check("BKG-10", "Booking", "Booking crossing break rejected", c == 409, (c, b))
c, b = book(A_GROOM, A_ALICE, "2026-12-23T15:00:00Z")
check("BKG-11", "Booking", "Booking on staff OFF day rejected", c == 409, (c, b))
c, b = req("POST", "/api/bookings", "A", {"serviceId": A_GROOM, "staffId": A_ALICE, "startAt": "2026-12-21T19:00:00Z"})
check("BKG-12", "Booking", "Missing customerName -> 400", c == 400, c)
c, b = book(str(uuid.uuid4()), A_ALICE, "2026-12-21T19:00:00Z")
check("BKG-13", "Booking", "Unknown service -> 404", c == 404, c)
c, b = book(A_GROOM, A_ALICE, "2026-12-21T19:00:00Z", extra={"tenantId": B_T, "endAt": "2026-12-21T19:05:00Z", "status": "CANCELLED"})
check("BKG-14", "Booking", "Client tenantId/endAt/status in body ignored", c == 201 and b["tenantId"] == A_T and b["endAt"].startswith("2026-12-21T20:30") and b["status"] == "CONFIRMED", b)
alice_bk = b.get("id")
c, d = req("GET", f"/api/bookings/{alice_bk}", "A")
check("BKG-15", "Booking", "GET booking details", c == 200 and d["customerName"] == "QA Tester" and d["petName"] == "Rex", d)
c, d = req("POST", f"/api/bookings/{alice_bk}/cancel", "A")
check("BKG-16", "Booking", "Cancel booking -> CANCELLED", c == 200 and d["status"] == "CANCELLED", d)
c, ids = avail(A_GROOM, "2026-12-21T19:00:00Z")
check("BKG-17", "Booking", "Cancelled slot available again", c == 200 and A_ALICE in ids, ids)
c, b = book(A_GROOM, A_ALICE, "2026-12-21T19:00:00Z", customer="Rebook")
check("BKG-18", "Booking", "Re-booking the freed slot succeeds", c == 201, (c, b))
c, _ = req("POST", f"/api/bookings/{alice_bk}/cancel", "A")
check("BKG-19", "Booking", "Cancelling already-cancelled booking -> 409", c == 409, c)
key = str(uuid.uuid4())
c1, b1 = book(A_BATH, A_CHARLIE, "2026-12-21T16:00:00Z", headers={"Idempotency-Key": key})
c2, b2 = book(A_BATH, A_CHARLIE, "2026-12-21T16:00:00Z", headers={"Idempotency-Key": key})
check("BKG-20", "Booking", "Idempotency-Key replay returns same booking", c1 == 201 and c2 in (200, 201) and b1.get("id") == b2.get("id"), (c1, c2))
c, b = req("GET", "/api/bookings?from=2026-12-21T00:00:00Z", "A")
check("BKG-21", "Validation", "GET /api/bookings missing 'to' -> 400 (not 500)", c == 400, f"HTTP {c}")
c, b = req("POST", "/api/bookings", "A", "{bad json")
check("BKG-22", "Validation", "Malformed booking JSON -> 400 (not 500)", c == 400, f"HTTP {c}")
c, b = book(A_GROOM, A_ALICE, "2020-01-06T15:00:00Z", customer="Past")
check("BKG-23", "Booking", "Booking in the past rejected (not explicitly required)", c in (400, 409, 422), f"HTTP {c}")
c, b = req("GET", f"/api/bookings?from=2026-12-21T00:00:00Z&to=2026-12-22T00:00:00Z&staffId={A_ALICE}", "A")
check("BKG-24", "Booking", "Calendar filter by staffId", c == 200 and all(x["staffId"] == A_ALICE for x in b) and len(b) >= 1, len(b) if c == 200 else b)
c, b = req("GET", f"/api/bookings?from=2026-12-21T00:00:00Z&to=2026-12-22T00:00:00Z&serviceId={A_BATH}", "A")
check("BKG-25", "Booking", "Calendar filter by serviceId", c == 200 and all(x["serviceId"] == A_BATH for x in b), len(b) if c == 200 else b)


# ---------------- CONCURRENCY (real Postgres) ----------------
def race(n, specs):
    barrier = threading.Barrier(n)
    out = []
    lock = threading.Lock()

    def w(i):
        svc, staff, start = specs[i % len(specs)]
        barrier.wait()
        c, b = book(svc, staff, start, customer=f"Racer{i}")
        with lock:
            out.append(c)
    ts = [threading.Thread(target=w, args=(i,)) for i in range(n)]
    [t.start() for t in ts]
    [t.join() for t in ts]
    return out


# Tuesday 2026-12-22 Alice 09-18 NY
codes = race(25, [(A_GROOM, A_ALICE, "2026-12-22T15:00:00Z")])
check("CON-01", "Concurrency", "25 simultaneous identical bookings -> exactly 1 success, rest 409",
      codes.count(201) == 1 and codes.count(409) == 24, {c: codes.count(c) for c in set(codes)})
codes = race(20, [(A_GROOM, A_ALICE, "2026-12-22T18:00:00Z"), (A_GROOM, A_ALICE, "2026-12-22T18:30:00Z"),
                  (A_BATH, A_ALICE, "2026-12-22T18:45:00Z"), (A_BATH, A_ALICE, "2026-12-22T19:00:00Z")])
check("CON-02", "Concurrency", "20 simultaneous overlapping bookings (different services/starts) same staff -> 1 success",
      codes.count(201) == 1 and all(c in (201, 409) for c in codes), {c: codes.count(c) for c in set(codes)})
codes = race(10, [(A_GROOM, A_ALICE, "2026-12-25T14:00:00Z"), (A_GROOM, A_BOB, "2026-12-23T14:00:00Z")])
check("CON-03", "Concurrency", "Concurrent bookings for different staff don't block each other (1 per staff)",
      codes.count(201) == 2, {c: codes.count(c) for c in set(codes)})
r = psql("booking_db", "INSERT INTO bookings(id,tenant_id,service_id,staff_id,start_at,end_at,status,customer_name) "
         f"SELECT gen_random_uuid(), tenant_id, service_id, staff_id, start_at + interval '10 minutes', end_at, 'CONFIRMED', 'direct' FROM bookings WHERE status='CONFIRMED' AND staff_id='{A_ALICE}' LIMIT 1;")
check("CON-04", "Concurrency", "DB EXCLUDE constraint rejects overlapping CONFIRMED row inserted directly via SQL",
      r.returncode != 0 and "no_overlapping_confirmed_bookings" in r.stderr, (r.stdout + r.stderr).strip()[:160])
r = psql("booking_db", "SELECT count(*) FROM (SELECT a.id FROM bookings a JOIN bookings b ON a.staff_id=b.staff_id AND a.id<>b.id "
         "AND a.status='CONFIRMED' AND b.status='CONFIRMED' AND a.start_at<b.end_at AND b.start_at<a.end_at) x;")
check("CON-05", "Concurrency", "No overlapping CONFIRMED bookings exist in DB after all tests", r.stdout.strip() == "0", r.stdout.strip())

# ---------------- API DOCS ----------------
for tid, p in [("DOC-01", "/v3/api-docs/booking"), ("DOC-02", "/v3/api-docs/catalog-staff"), ("DOC-03", "/v3/api-docs/tenant-identity")]:
    c, b = req("GET", p, tok=None)
    check(tid, "Docs", f"OpenAPI spec served via gateway {p}", c == 200 and isinstance(b, dict) and "paths" in b, f"HTTP {c}")
c, b = req("GET", "/swagger-ui.html", tok=None)
check("DOC-04", "Docs", "Swagger UI reachable at gateway /swagger-ui.html", c in (200, 302), f"HTTP {c}")

json.dump(results, open("/tmp/rl-test/results.json", "w"), indent=1)
p = sum(1 for r in results if r[3] == "PASS")
print(f"\nTOTAL {len(results)}  PASS {p}  FAIL {len(results) - p}")
