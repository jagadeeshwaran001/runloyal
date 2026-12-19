import sys, time, json, threading, uuid, urllib.parse
sys.argv = ["x"]
exec(open("/tmp/rl-test/e2e.py").read().split("# ---------------- AUTH ----------------")[0])
import jwt as pyjwt
from cryptography.hazmat.primitives import serialization

apps = json.load(urllib.request.urlopen(urllib.request.Request("http://localhost:18761/eureka/apps", headers={"Accept": "application/json"})))
ports = {a["name"]: a["instance"][0]["port"]["$"] for a in apps["applications"]["application"]}
ID = f"http://localhost:{ports['TENANT-IDENTITY-SERVICE']}"
CT = f"http://localhost:{ports['CATALOG-STAFF-SERVICE']}"
BK = f"http://localhost:{ports['BOOKING-SERVICE']}"

key = serialization.load_pem_private_key(open("/tmp/rl-test/key.pem", "rb").read(), password=None)
exp = pyjwt.encode({"iss": OIDC + "/oauth2/default", "sub": "okta|happypaws-admin", "iat": int(time.time()) - 7200,
                    "exp": int(time.time()) - 3600}, key, algorithm="RS256", headers={"kid": "test-kid"})
c, _ = req("GET", "/api/services", tok=exp)
check("AUTH-16", "Auth", "Expired token rejected (401)", c == 401, c)
wrong_iss = pyjwt.encode({"iss": "https://evil.example.com/oauth2/default", "sub": "okta|happypaws-admin",
                          "exp": int(time.time()) + 600}, key, algorithm="RS256", headers={"kid": "test-kid"})
c, _ = req("GET", "/api/services", tok=wrong_iss)
check("AUTH-17", "Auth", "Token with wrong issuer rejected (401)", c == 401, c)

# DEF-05: internal endpoints authenticate the relayed user token and ignore a tenantId parameter
c, b = req("GET", f"/internal/catalog/availability-context?tenantId={B_T}&serviceId={B_TRAIN}&dayOfWeek=1", "A", base=CT)
check("AUTH-20", "Auth", "Tenant A token + tenantId=B on internal catalog -> 404, no B data", c == 404 and "Diana" not in str(b), f"HTTP {c}")
c, b = req("GET", f"/internal/catalog/availability-context?serviceId={A_GROOM}&dayOfWeek=1", "A", base=CT)
check("AUTH-21", "Auth", "Internal catalog derives tenant from token (own service -> 200)", c == 200 and b.get("serviceId") == A_GROOM, f"HTTP {c}")
c, b = req("GET", "/internal/users/by-subject/okta%7Cpawsplay-admin", "A", base=ID)
check("AUTH-22", "Auth", "Internal identity refuses another user's subject (403)", c == 403 and B_T not in str(b) and "pawsplay.test" not in str(b), f"HTTP {c}")
c, b = req("GET", "/internal/users/by-subject/okta%7Chappypaws-admin", "A", base=ID)
check("AUTH-23", "Auth", "Internal identity resolves the token's own subject (200)", c == 200 and b.get("tenantId") == A_T, f"HTTP {c}")

# DEF-12: RBAC on cancel
c, b = book(A_BATH, A_CHARLIE, "2026-12-28T17:00:00Z", tok="AS", customer="StaffRole")
check("RBAC-01", "Auth", "STAFF role can create bookings (201)", c == 201, f"HTTP {c}")
if c == 201:
    c2, _ = req("POST", f"/api/bookings/{b['id']}/cancel", "AS")
    _, still = req("GET", f"/api/bookings/{b['id']}", "A")
    check("RBAC-02", "Auth", "STAFF role cannot cancel bookings (403, booking unchanged)", c2 == 403 and still["status"] == "CONFIRMED", f"HTTP {c2}")
    c3, d = req("POST", f"/api/bookings/{b['id']}/cancel", "A")
    check("RBAC-03", "Auth", "TENANT_ADMIN can cancel the same booking", c3 == 200 and d["status"] == "CANCELLED", f"HTTP {c3}")

# DEF-08: deactivation is immediate (no principal cache)
req("GET", "/api/services", "B")
psql("tenant_db", "UPDATE users SET status='INACTIVE' WHERE okta_subject='okta|pawsplay-admin';")
c, _ = req("GET", "/api/me", "B")
c2, _ = req("GET", "/api/services", "B")
c3, _ = req("GET", f"/api/bookings?from=2026-12-21T00:00:00Z&to=2026-12-22T00:00:00Z", "B")
check("AUTH-18", "Auth", "Deactivated user denied (/api/me)", c == 403, c)
check("AUTH-19", "Auth", "Deactivated user denied immediately on catalog and booking APIs", c2 == 403 and c3 == 403, (c2, c3))
psql("tenant_db", "UPDATE users SET status='ACTIVE' WHERE okta_subject='okta|pawsplay-admin';")
c, _ = req("GET", "/api/services", "B")
check("AUTH-24", "Auth", "Re-activated user regains access immediately", c == 200, c)

# DEF-07: idempotency under concurrency + key reuse
k = str(uuid.uuid4())
barrier = threading.Barrier(8)
out = []
def w(i):
    barrier.wait()
    out.append(book(A_BATH, A_CHARLIE, "2026-12-28T19:00:00Z", customer=f"Idem{i}", headers={"Idempotency-Key": k}))
ts = [threading.Thread(target=w, args=(i,)) for i in range(8)]
[t.start() for t in ts]; [t.join() for t in ts]
codes = [o[0] for o in out]
ids_ = {o[1].get("id") for o in out if o[0] in (200, 201)}
r = psql("booking_db", f"SELECT count(*) FROM idempotency_records WHERE idempotency_key='{k}';")
check("BKG-26", "Booking", "8 concurrent retries with same Idempotency-Key all return the same booking",
      all(c in (200, 201) for c in codes) and len(ids_) == 1 and r.stdout.strip() == "1", {c: codes.count(c) for c in set(codes)})
c, b = book(A_BATH, A_CHARLIE, "2026-12-28T20:00:00Z", headers={"Idempotency-Key": k})
check("BKG-29", "Booking", "Reusing an Idempotency-Key for a different slot -> 409 IDEMPOTENCY_KEY_REUSED",
      c == 409 and isinstance(b, dict) and b.get("code") == "IDEMPOTENCY_KEY_REUSED", (c, b.get("code") if isinstance(b, dict) else b))

# DEF-09 / DEF-10: range + past validation
c, b = req("GET", "/api/bookings?from=2026-12-22T00:00:00Z&to=2026-12-21T00:00:00Z", "A")
check("BKG-27", "Validation", "from > to on calendar query rejected (400)", c == 400, f"HTTP {c}")
c, b = req("GET", "/api/bookings?from=2026-01-01T00:00:00Z&to=2026-12-31T00:00:00Z", "A")
check("BKG-28", "Validation", "Calendar range > 62 days rejected (400)", c == 400, f"HTTP {c}")
c, b = book(A_GROOM, A_ALICE, "2020-01-06T15:00:00Z", customer="Past")
check("BKG-30", "Booking", "Past booking -> 409 SLOT_IN_PAST", c == 409 and b.get("code") == "SLOT_IN_PAST", (c, b.get("code") if isinstance(b, dict) else b))
c, ids = avail(A_GROOM, "2020-01-06T15:00:00Z")
check("BKG-31", "Availability", "Available-staff for a past slot returns no staff", c == 200 and ids == [], ids)

# DEF-14: break/unavailable validation
c, b = req("POST", f"/api/staff/{A_CHARLIE}/availability", "A", {"dayOfWeek": 7, "startTime": "06:00", "endTime": "07:00", "type": "BREAK"})
check("AV-BRK", "Availability", "Break on a day with no working window rejected (400)", c == 400, f"HTTP {c}")
_, before = avail(A_BATH, "2026-12-21T20:15:00Z")
c, _ = req("POST", f"/api/staff/{A_CHARLIE}/availability", "A", {"dayOfWeek": 1, "startTime": "15:00", "endTime": "16:00", "type": "UNAVAILABLE"})
c2, ids = avail(A_BATH, "2026-12-21T20:15:00Z")
check("AV-UNAV", "Availability", "UNAVAILABLE period subtracts from schedule (Charlie eligible before, excluded after)", A_CHARLIE in before and c == 201 and A_CHARLIE not in ids, (before, c, ids))
c, b = req("POST", f"/api/staff/{A_CHARLIE}/availability", "A", {"dayOfWeek": 1, "startTime": "15:30", "endTime": "16:30", "type": "BREAK"})
check("AV-OVL", "Availability", "BREAK overlapping an UNAVAILABLE window rejected (409)", c == 409, f"HTTP {c}")
c, _ = req("POST", f"/api/staff/{A_BOB}/availability", "A", {"dayOfWeek": 3, "startTime": "12:00", "endTime": "13:00", "type": "BREAK"})
c2, b = req("DELETE", f"/api/staff/{A_BOB}/availability/11111111-3000-0000-0000-000000000007", "A")
check("AV-DEL", "Availability", "WORKING window containing a break cannot be deleted (409)", c == 201 and c2 == 409, (c, c2))

# DEF-13: concurrent overlapping window inserts
barrier = threading.Barrier(6)
out = []
def aw(i):
    barrier.wait()
    out.append(req("POST", f"/api/staff/{A_CHARLIE}/availability", "A",
                   {"dayOfWeek": 7, "startTime": "09:00", "endTime": f"1{i}:00", "type": "WORKING"})[0])
ts = [threading.Thread(target=aw, args=(i,)) for i in range(6)]
[t.start() for t in ts]; [t.join() for t in ts]
r = psql("catalog_db", f"SELECT count(*) FROM staff_availability WHERE staff_id='{A_CHARLIE}' AND day_of_week=7 AND type='WORKING';")
check("AV-CONC", "Availability", "6 concurrent overlapping WORKING inserts -> exactly 1 created",
      out.count(201) == 1 and out.count(409) == 5 and r.stdout.strip() == "1", ({c: out.count(c) for c in set(out)}, r.stdout.strip()))

# DEF-06: error mapping
c, b = req("POST", "/api/bookings", "A", "plain", headers={"Content-Type": "text/plain"}, base=BK)
check("ERR-01", "Validation", "Wrong content type -> 415 (not 500)", c == 415, f"HTTP {c}")
c, b = req("PUT", f"/api/bookings/{A_BOOKING}", "A", base=BK)
check("ERR-02", "Validation", "Unsupported method -> 405 (not 500)", c == 405, f"HTTP {c}")
c, b = req("GET", "/api/bookings/search?limit=abc", "A")
check("ERR-03", "Validation", "Non-numeric search limit -> 400 (not 500)", c == 400, f"HTTP {c}")
c, b = req("GET", "/api/nope", "A", base=BK)
check("ERR-04", "Validation", "Unknown path -> 404 (not 500)", c == 404, f"HTTP {c}")
c, b = req("POST", "/api/bookings", "A", "{bad json")
check("ERR-05", "Validation", "Malformed JSON -> 400 with code MALFORMED_REQUEST", c == 400 and b.get("code") == "MALFORMED_REQUEST", (c, b))

json.dump(results, open("/tmp/rl-test/results2.json", "w"), indent=1)
p = sum(1 for r in results if r[3] == "PASS")
print(f"\nTOTAL {len(results)}  PASS {p}  FAIL {len(results) - p}")
