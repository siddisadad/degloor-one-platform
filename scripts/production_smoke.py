#!/usr/bin/env python3
"""Non-mutating release probe. Test only a locally started candidate or approved HTTPS endpoint."""
import json
import os
import uuid
from urllib.parse import urlparse
from urllib.request import Request, urlopen
from urllib.error import HTTPError

base = os.environ.get("RELEASE_BASE", "http://127.0.0.1:8080").rstrip("/")
parsed = urlparse(base)
assert parsed.scheme == "https" or (parsed.scheme == "http" and parsed.hostname in {"127.0.0.1","localhost"}), "HTTPS or local loopback only"
assert parsed.username is None and parsed.password is None and parsed.path == "" and not parsed.query and not parsed.fragment
edge = os.environ.get("RELEASE_EDGE", "false").lower() == "true"

def call(path, method="GET", data=None, expected=200, headers=None):
    request = Request(base + path, method=method, data=data, headers=headers or {})
    try:
        with urlopen(request, timeout=15) as response:
            status, head, raw = response.status, response.headers, response.read()
    except HTTPError as response:
        status, head, raw = response.code, response.headers, response.read()
    assert status == expected, (path, status, expected)
    print(f"PASS {method} {path} ({status})")
    return head, raw

_, health = call("/healthz" if edge else "/actuator/health/readiness")
assert json.loads(health) == {"status":"UP"}
headers, _ = call("/api/v1/platform/notice", headers={"X-Request-ID":"client-controlled"})
assert str(uuid.UUID(headers["X-Request-ID"])) == headers["X-Request-ID"]
assert headers["X-Request-ID"] != "client-controlled"
assert "no-store" in headers["Cache-Control"]
headers, error = call("/api/v1/users/me", expected=401)
assert json.loads(error)["traceId"] == headers["X-Request-ID"]
headers, _ = call("/api/v1/admin/users", expected=401)
assert "no-store" in headers["Cache-Control"]
_, response = call("/api/v1/payments/webhook", "POST", b"{}", 503, {"Content-Type":"application/json"})
assert json.loads(response)["code"] == "HTTP_503"
for path in ("/swagger-ui.html","/swagger-ui/index.html","/v3/api-docs","/v3/api-docs.yaml","/v3/api-docs/01-account"):
    call(path, expected=404 if edge else 401)
if edge:
    headers, _ = call("/")
    for name in ("Strict-Transport-Security","Content-Security-Policy","X-Content-Type-Options","X-Frame-Options"):
        assert headers.get(name), name
    call("/actuator/health", expected=404)
print("PASS release probe: readiness, anonymous authorization, request correlation, no-store and disabled simulation.")
