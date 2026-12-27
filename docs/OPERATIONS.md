# DEGLOOR ONE — Operations and recovery runbook (0.8.0)

> **Historical PostgreSQL baseline:** for the current MySQL 8.4 runtime, upgrade, deployment and recovery instructions, see [MySQL release readiness](MYSQL_RELEASE_READINESS.md). PostgreSQL validation results remain historical, not current MySQL release evidence.

Development foundation for authorized local operators. Do not use real customer data in a development stack. This runbook is not an approved production disaster recovery plan.

## Administrator provisioning and incident response

- Default local bootstrap role is ADMIN. For a **new** synthetic administrative account, set APP_ADMIN_EMAIL, APP_ADMIN_PASSWORD and explicitly APP_ADMIN_ROLE=SUPER_ADMIN only when delegated administration is required. An existing ADMIN cannot be elevated using environment changes; no API grants SUPER_ADMIN. Remove bootstrap credentials after successful provisioning. Do not commit secrets or share administrator accounts.
- Only SUPER_ADMIN may grant or revoke ADMIN from another eligible account. Role changes revoke existing sessions. User sign-in suspension is deliberately limited to accounts without operational profiles or open commerce/services/recruitment work; investigate active work first. Use explicit session revocation to require new authentication, or business listing suspension when there are no open orders.
- Investigate through Operations → Administration & security → Audit log and specialist queues. Preserve evidence, record reason without copying personal data or secrets, revoke sessions where eligible, coordinate outstanding transactions with designated operator, and re-test before restoration. Existing in-flight authorized requests may finish; immediately block at trusted edge for production incident containment.
- Before pilot: establish distinct admin identity and MFA, protected recovery and approval policy, HTTPS/secure proxy, secret rotation, least-privilege DB role, structured security event logging and protected centralized audit storage, vulnerability scans, retention/redaction procedures and incident escalation. Current application audit rows are read-only through API, not tamper-proof database records.

## Health and abuse controls

- Public actuator health reveals only status; authenticated operational summary reads actual database counts, process uptime and process-local rate limit rejection count. Query success is not a guarantee of dependencies, service health or SLO.
- Configuration: APP_RATE_LIMIT_API_PER_MINUTE=1200, APP_RATE_LIMIT_AUTH_PER_MINUTE=60, APP_RATE_LIMIT_CAPACITY=20000; strictly positive limits, capacity 2–200000. Fixed minute windows by direct peer address, one API bucket and separate login/register/refresh buckets; preflight exempt. 429 includes Retry-After. This local mechanism is independent per replica; forwarded headers are deliberately ignored (reverse proxies/NAT share an address). No persistent bans or per-account failure counter.
- For a public pilot, put distributed per-account/client rate controls at a trusted gateway, establish correct trusted proxy boundary, choose stricter limits using measured legitimate traffic and load tests, monitor 429/401/403/5xx, PostgreSQL connections, disk, query latency, backup freshness and queue age. Enable alerts externally. Do not simply trust X-Forwarded-For supplied by clients.
- To remove expired refresh sessions only, use the admin cleanup action. It does not terminate current sessions or implement data retention.

## Database backup foundation (manual, offline operator)

Prerequisites: PostgreSQL 16 same-major client tools (pg_dump, pg_restore, psql), Bash, sha256sum, secure backup directory, database credentials via protected .pgpass/PGPASSFILE or secret management. No passwords in shell arguments, source code or archive names. Run against an explicitly selected permitted DB. Archives contain sensitive database rows, including credential hashes and personal data: restrict access, encrypt at rest and in transit, and use an approved retention and offsite policy. Never commit archives or upload them into chat. Archive checksums detect accidental changes, not authenticity.

Example for a local PostgreSQL database; use your authorized target and protected credentials:

```sh
export PGHOST=127.0.0.1 PGPORT=5432 PGUSER=degloorone PGDATABASE=degloorone
# Set PGPASSFILE to a protected credential file if appropriate.
mkdir -m 700 -p "$HOME/degloorone-backups"
scripts/operations/backup.sh "$HOME/degloorone-backups/degloorone-$(date +%Y%m%d-%H%M%S).dump"
```

The script requires psql/pg_dump/pg_restore to match the server major version: newer clients may generate archive settings an older server cannot restore. It creates a custom-format dump under a restricted umask, checks the archive catalogue and publishes an archive plus SHA-256 checksum without overwriting. Do not assume the catalogue check proves recoverability. This backs up a database's schema and data, not global PostgreSQL roles, grants, secret manager, deployment configuration or future object-storage contents.

## Recovery drill (not a production overwrite)

- Choose a trusted archive, verify its provenance and checksum. PostgreSQL archives may contain executable SQL; do not restore an untrusted dump. Use an **isolated**, newly provisioned recovery PostgreSQL instance or a separate empty database named recovery_<unique>. Keep clients disconnected and prevent concurrent writes until validation. Never point restore at the live application database.
- Provision required owner/roles and privileges separately. Set PGHOST/PGPORT/PGUSER for the recovery instance and explicitly set PGDATABASE to the chosen recovery name. Run:

```sh
export PGDATABASE=recovery_drill_01
scripts/operations/restore-to-empty.sh "$HOME/degloorone-backups/degloorone-<actualTimestamp>.dump" recovery_drill_01
```

The script checks explicit target name, actual connected database, emptiness, archive checksum and catalogue, and matching server/client/archive major versions; executes pg_restore in a single transaction without --clean, --create, or dropping the live database. It cannot guarantee isolation from concurrent external writes: isolate access beforehand. If the restore fails, inspect errors; provision a fresh target rather than overriding protections.

After restoring, verify expected Flyway versions/checksums, row counts, foreign keys, admin & ownership checks, historical order/payment snapshots, private case access and public discovery with a separate test application. Do not run synthetic smoke tests on actual restored production records. Depending on the incident, revoke restored sessions and rotate secrets through an approved recovery procedure. Record backup time, recovery time, objective validation and authorization before any controlled traffic switch.

A recurring encrypted backup policy, tested recovery objectives (RPO/RTO), PITR/WAL, replication, automated scheduled jobs, actual restore drill and external monitoring are still required before production. No backup/restore web endpoint exists.

## v1.0.0 RC1
Production deployment packaging and instructions are not maintained in this repository. Local development uses separately started backend, web and database processes. The production profile accepts only a configured direct proxy peer for its overwritten client-address header and uses a separate readiness endpoint with the database included. Production request telemetry does not log raw request paths, bodies, credentials or IP addresses. Automated production backup/restore drills are not configured; actual RPO/RTO and offsite backup evidence remain acceptance gates.
