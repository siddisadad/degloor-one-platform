# DEGLOOR ONE — Production deployment (v1.0.0 RC1)
**DESHMUKH TECHNOLOGIES LLP** | Deployment and operations guide | Status: candidate, not authorized for public launch

## Architecture and deliberate limitations

Single Linux host deployment (Docker Engine + Compose v2 with `--wait`). DNS and public TLS terminate at Caddy, which serves the compiled React SPA and same-origin API. Native apps use the same public HTTPS API. Private Docker networks isolate Java API and PostgreSQL; no host port is published for either. The edge is directly Internet-facing. The application accepts a canonical client address only from the fixed gateway peer (172.30.42.2), after the gateway overwrites the header. Do not place an external CDN/load balancer in front without redesigning and testing trusted client IP handling. Local rate limits are per process, not distributed. The example subnet must not overlap host networks; if changed, update both static gateway address and application trusted address together.

This is a single-host release candidate, not HA or a managed cloud deployment. It does not include production domains, credentials, live UPI, SMS/push, GPS, admin MFA, electronic settlement, app-store keys, centralized monitoring, external WAF or an independent security assessment. The runtime app role is not superuser but owns/creates application objects for Flyway; separation into migrator and DML-only runtime role and managed encrypted DB connections are future hardening. Database secrets are provided as container environment variables accessible to authorized host operators. Restrict Docker socket access; use an organization-approved secret manager and encrypted backup storage before public launch.

## 1. Prerequisites and change control

- Approved Linux host, controlled SSH access, dedicated firewall (public TCP 80/443, optional UDP 443 only; SSH restricted to operator network), patched OS/runtime, adequate disk, TLS/DNS ownership, and monitoring.
- Freeze the branch at an approved commit, complete CI/security checks, review dependency and image digests, approve the release checklist. Keep the previous known-good image digests and schema compatibility notes.
- Do not reuse development volumes or credentials. Back up the existing authorized database and test restoration before changing versions. The production initialization script runs only on a fresh PostgreSQL data directory. Existing databases require a separate reviewed privilege and migration procedure. Never delete a production volume to repeat initialization.
- Production checkout supports cash only. Real online payment processing, refunds and financial compliance are separate gates, not implied by this release.

## 2. Private configuration

From the repository root:

```sh
umask 077
mkdir -p "$HOME/.config/degloorone"
cp deployment/.env.production.example "$HOME/.config/degloorone/production.env"
chmod 600 "$HOME/.config/degloorone/production.env"
# Edit the file in a secure editor:
# APP_PRODUCTION_DOMAIN=<approved DNS hostname>
# ACME_EMAIL=<responsible operator>
# POSTGRES_ADMIN_PASSWORD=<independent openssl rand -hex 32 result>
# APP_DB_PASSWORD=<different openssl rand -hex 32 result>
python3 scripts/operations/production_preflight.py "$HOME/.config/degloorone/production.env"
```

No actual domain or secrets have been selected. The validator checks syntax, permissions, distinct secret shape and common mistakes; it does not verify DNS, entropy, host ownership, compliance or certificate availability. Never commit credentials or shell history containing them. Do not run `docker compose config` without `--quiet` because rendered environment values can reveal secrets. Use the same env file, project name and Compose file for every command. Ensure shell variables do not override the private env file.

```sh
dco() { docker compose --env-file "$HOME/.config/degloorone/production.env" -f deployment/compose.production.yaml "$@"; }
dco config --quiet
dco build
dco up -d --wait db
```

The PostgreSQL init script creates a restricted application login and grants schema creation/usage and DB connect only. The production API checks effective privileges before Flyway; migration uses that datasource and cannot run clean. The DB admin password is not passed to the API. Docker images are version-tagged, not immutable digest-pinned; qualification and digest recording are mandatory before release promotion.

## 3. One-time administrator provisioning (isolated)

Do not start the edge first. Provision only a newly authorized initial SUPER_ADMIN; the process binds to loopback **inside its container**, does not publish a port and exits after transactional provisioning. Never use this to elevate an existing customer, replace an existing admin or create additional super admins. If the original account is missing/compromised, follow approved recovery, not a bypass.

```sh
read -r -p "Initial administrator email: " APP_ADMIN_EMAIL
read -r -s -p "Initial administrator password: " APP_ADMIN_PASSWORD; printf '\n'
export APP_ADMIN_EMAIL APP_ADMIN_PASSWORD
dco run --rm --no-deps \
  -e APP_ADMIN_EMAIL -e APP_ADMIN_PASSWORD -e APP_ADMIN_ROLE=SUPER_ADMIN \
  -e APP_PROVISIONING_ONLY=true -e SERVER_ADDRESS=127.0.0.1 api
result=$?
unset APP_ADMIN_EMAIL APP_ADMIN_PASSWORD
test "$result" -eq 0 || { echo "Provisioning failed; stop and investigate"; exit 1; }
```

Use a unique password of at least 20 characters and at most 72 UTF-8 bytes. Credentials must not be placed in command-line arguments or logged. A normal serving process refuses bootstrap credentials, payment simulator or unapproved forwarded-header strategy. It requires at least one active SUPER_ADMIN before readiness. A restricted role is checked before migration. For production admin use, MFA and restricted access policy remain approval gates.

## 4. Start and verify candidate

Only after infrastructure and approval gates are satisfied (or on isolated staging):

```sh
dco up -d --wait api
dco ps
# API/DB private: run internal readiness in its own container.
dco exec -T api curl -fsS http://127.0.0.1:8080/actuator/health/readiness
# After DNS/firewall/ACME preconditions and explicit permission:
dco up -d edge
# Replace with the approved staging/public HTTPS URL; read-only probe only.
RELEASE_BASE=https://YOUR-APP-DOMAIN RELEASE_EDGE=true python3 scripts/production_smoke.py
```

Caddy must obtain a trusted certificate and HTTP must redirect to HTTPS. The public /healthz route exposes only readiness status; actuator paths are blocked externally. Test same-origin web, Android and iOS in staging. The API supplies generated X-Request-ID and response errors share that trace ID; API telemetry logs method/status/duration without raw user paths, bodies, tokens, IPs or queries. Logs are not tamper-proof. Watch service readiness, 429/401/403/5xx, latency, disk, database connections and backup age in a separate approved collector. Do not run mutation smoke tests against real production data.

## 5. Backups, rollback and recovery

Use the PostgreSQL same-major backup/restore scripts in [OPERATIONS.md](OPERATIONS.md), with approved encrypted archives, separate isolated recovery database, verified SQL/schema/history and privacy-controlled access. Set measurable RPO/RTO, drill restore, and monitor successful backups. Also back up distribution metadata, Caddy certificate storage and external configuration under appropriate access controls. Database dumps are sensitive. Never upload or commit them. The CI-only production overlay opens the API on runner loopback and runs a synthetic backup/restore; never use it for a live server.

Before deployment upgrade: stop new orders in a coordinated maintenance window if needed, record image digests and DB migration version, back up, start candidate, confirm readiness and approved smoke checks. In case of failure, withdraw traffic; restore previous app/edge images only if schema-compatible. Do not automatically reverse Flyway migrations or overwrite the live database. If recovery requires restoring data, isolate a new database, verify data integrity and access, authorize the switch, then rotate or revoke restored sessions as appropriate. Record any data loss window and incident decisions. Do not run `docker compose down -v` on production. Only isolated synthetic CI uses that cleanup.

## 6. Credentials and services still needed

- Approved staging/production domain, DNS, hosting and authorized operator contact.
- Payment provider and commercial/legal/finance approval if enabling digital payments (cash-only pilot otherwise; simulator stays disabled).
- Approved app store IDs, signing files, organization developer accounts and secure CI signing.
- Monitoring alert routing, external vulnerability and performance tests, privacy policy, support policy and data retention controls.

The official launch is a management decision after documented qualification, not a consequence of building an image.
