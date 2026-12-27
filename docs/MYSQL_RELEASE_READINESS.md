# DEGLOOR ONE — MySQL release-candidate remediation

**Deshmukh Technologies LLP | Critical stability and security remediation | 27 December 2026**

The application now targets MySQL 8.4 and Java 21. Original requirements and earlier PostgreSQL validation records remain unchanged as historical evidence. The MySQL conversion is a technical design deviation from those specifications and needs owner approval before an official production release.

## Upgrade and data protection

- Back up an existing MySQL database and test restoration to a separate instance first.
- Flyway V11 and V12 are additive repairs to the existing V1–V10 chain. They restore order totals, missing history tables, uniqueness and workflow integrity. Existing duplicate or invalid data is a **stop condition**; do not drop constraints, delete records, manually edit Flyway history, or retry a partially applied MySQL DDL migration without a reviewed recovery plan.
- MySQL DDL is not fully transactional across a Flyway migration. Take a recoverable snapshot and schedule downtime; verify all payment amounts against order snapshots before launch. V11 derives missing totals only and rejects inconsistent non-null values.
- An existing PostgreSQL deployment needs an explicit data conversion and reconciliation project. Do not reuse PostgreSQL storage or Flyway metadata with MySQL.
- Demo seed data is opt-in at the time V10 runs. Production refuses a database containing demo businesses, providers or employers. Use a clean production database or reviewed cleanup migration; do not remove historic data blindly.

## Single-server deployment candidate

The optional production Compose definition restores the HTTPS edge, private API and private MySQL database, with a non-root API process and production profile. The compose image uses MySQL's initialization of a database-scoped application account; changing environment variables does not rotate existing database credentials. The API requires TLS encryption to the database on the private Docker network. For a remote managed DB use a verified CA and `sslMode=VERIFY_IDENTITY`.

1. Install Docker Engine and Compose, prepare secure server access, DNS and a public HTTPS hostname. Use a dedicated host; review network/subnet conflicts and image vulnerability scans.
2. Copy `deployment/.env.production.example` to `deployment/.env.production`, set restrictive permissions (600), provide **different randomly generated 32+ character** DB administrator and app passwords, actual public domain and ACME email; never commit this file.
3. Run the preflight: `python3 scripts/operations/production_preflight.py deployment/.env.production`.
4. Start only the database: `docker compose --env-file deployment/.env.production -f deployment/compose.production.yaml up -d db`. Verify the account has grants only on `degloorone.*`, with no global or delegated privileges.
5. Provision the initial super administrator in isolation using a temporary API container with no published ports, loopback binding, and temporary credentials supplied by your secret manager or shell environment. Example (set APP_ADMIN_EMAIL and APP_ADMIN_PASSWORD in your private shell first):

   ```bash
   docker compose --env-file deployment/.env.production -f deployment/compose.production.yaml run --rm \
     -e APP_ADMIN_EMAIL -e APP_ADMIN_PASSWORD -e APP_ADMIN_ROLE=SUPER_ADMIN \
     -e APP_PROVISIONING_ONLY=true -e SERVER_ADDRESS=127.0.0.1 api
   unset APP_ADMIN_EMAIL APP_ADMIN_PASSWORD
   ```

   Wait for successful isolated startup/provisioning, then stop the temporary container if it does not exit; verify the user through an authorized database inquiry. The serving API rejects bootstrap credentials.
6. Build and start the API and edge: `docker compose --env-file deployment/.env.production -f deployment/compose.production.yaml up -d --build`. Check health, HTTPS, restricted actuator exposure, admin login, access isolation and rollback plan before accepting live traffic. Never enable sandbox payments on production.

This configuration is a deployment candidate, not evidence of a live deployment, certification or a completed security assessment.

## MySQL backup / recovery

Use matching MySQL 8.4 tools, Bash, sha256sum, a restricted client account and a protected client options file (chmod 600). Use TLS with CA/identity verification for a remote host. Keep backups encrypted at rest and outside the repository. Avoid DDL during a consistent backup.

```ini
[client]
host=127.0.0.1
port=3306
user=authorized_backup_account
password=YOUR_PROTECTED_SECRET
```

```bash
export MYSQL_DEFAULTS_FILE=/secure/backup.cnf MYSQL_DATABASE=degloorone
scripts/operations/backup.sh /secure/degloorone.sql
# Provision a distinct empty recovery schema on an isolated server and a recovery-only account.
export MYSQL_DEFAULTS_FILE=/secure/recovery.cnf MYSQL_DATABASE=recovery_drill01
scripts/operations/restore-to-empty.sh /secure/degloorone.sql recovery_drill01
```

Restore only a trusted operator-created dump; checksum verifies integrity, not authorship. The restore guard requires an empty recovery_ schema. MySQL DDL commits implicitly; discard a partial failed recovery and start a new isolated database. Validate schema versions, counts, order/payment reconciliation, authentication and access controls before promoting recovered data.

## Release gates

- Hosted GitHub CI passes after the change; current runner access and startup need verification.
- Full Android/iOS signed build, device testing, and store review.
- Real payment gateway integration, settlement/refund and reconciliation tests (sandbox is development-only).
- Production secrets, TLS, backup/restore exercise, monitoring, load testing, data protection/compliance and stakeholder sign-off.

## Local remediation validation — 27 December 2026

| Check | Result |
|---|---|
| Java 21 compilation and JUnit | 24/24 passed |
| MySQL 8.4.13.1, fresh isolated fixture | Flyway V1–V12 applied; health ready |
| Full API smoke (local sandbox enabled) | 749 HTTP checks passed; assertions completed |
| Order/payment persistence | 17 fixture orders; zero mismatches between total, payment amount and subtotal minus discount plus fee |
| Backup/recovery | Restored row counts matched on 46 tables; refused populated recovery schema |
| Production safeguards | TLS-connected restricted-account provisioning succeeded; global-privilege account rejected before Flyway migration |
| Web | 6/6 tests passed, including late refresh after logout/account switch; Vite production build succeeded |
| Mobile changes | Demo badges corrected; local Flutter analysis/test could not be completed due to environment network restrictions; requires CI/device verification |
| Docker / hosted CI / real payments | Not locally verified; deployment candidate only |

The backend tests used Java's compiler and the resolved Spring Boot/JDBC/Flyway libraries rather than a full Maven build. Flyway 11.7.2 emitted a compatibility advisory for MySQL 8.4; although the real migrations and smoke checks passed, evaluate upgrading Flyway in a separate verified dependency update. Historical PostgreSQL tests do not demonstrate current MySQL production readiness.


## Next stabilization increment — populated upgrade and production gate

Production now requires an explicit non-fallback MySQL TLS mode (`REQUIRED`, `VERIFY_CA` or `VERIFY_IDENTITY`) and verifies the negotiated session cipher. Use `VERIFY_IDENTITY` and a trusted CA for a remote managed database. The private Compose DB network currently uses `REQUIRED`. The guard rejects a partial Flyway target, disabled migration validation, baseline-on-migrate and out-of-order migration in production.

On an existing V10+ schema, the production migration strategy checks cash payment amounts against the immutable checkout snapshot, detects missing payment rows, and refuses inconsistent persisted totals before migration. It also rejects demo listings and sandbox payment records. For V10/V11, duplicate defaults, featured placements, SKU/variant keys, active delivery assignments and duplicate payment attempt states are checked before nontransactional DDL. It rechecks production data after migration. These checks report a stop condition; they do not repair or delete legacy financial records. Back up and test on an isolated restored database first; other malformed legacy data may still cause MySQL DDL to fail.

The opt-in `MysqlUpgradeTest` requires an **empty, disposable, schema-scoped MySQL 8.4 database** named `deglooroneupgrade` (or the same prefix followed by digits) on loopback, with TLS enabled. It refuses nonempty schemas and creates synthetic data only. Example after provisioning that disposable database and user:

```bash
export DEGLOOR_UPGRADE_JDBC_URL='jdbc:mysql://127.0.0.1:3306/deglooroneupgrade?sslMode=REQUIRED'
export DEGLOOR_UPGRADE_DB_USER='<disposable-schema-user>'
read -rs DEGLOOR_UPGRADE_DB_PASSWORD; export DEGLOOR_UPGRADE_DB_PASSWORD
mvn -B -f backend/pom.xml -Dtest=MysqlUpgradeTest test
unset DEGLOOR_UPGRADE_DB_PASSWORD
```

The CI workflow now runs a separate populated upgrade/production gate job, independent backend and web tests, Flutter analysis/debug build, and a live mobile integration job consuming the tested backend JAR. Each integration service has its own disposable schema, dynamic runner port, readiness-based startup and bounded execution. The CI-only API helper rejects unapproved or non-loopback targets. Do not use these test commands against a live database. Hosted jobs remain unverified until GitHub runners can actually start.

### Local validation — 27 December 2026

- Java 21 / JUnit: **26 tests passed**, including an actual populated version-10 to version-12 upgrade using MySQL 8.4.13.1.
- Verified old nullable and populated totals, retained orders, payments, items and history, created omitted history tables, and enforced uniqueness/check constraints. A mismatched payment and duplicate default address each blocked migration at V10 before DDL; TLS-disabled, demo and sandbox cases were rejected.
- Production profile on the populated upgraded fixture: isolated initial administrator provisioning and all five HTTP release probes passed, with the sandbox disabled.
- GitHub Actions run [#21](https://github.com/siddisadad/degloor-one-platform/actions/runs/52106094694) failed both attempts at job startup. GitHub's annotations identified an account-level billing lock. Repository code changes cannot remove this restriction. Resolve account billing and rerun the new workflow.
- Local validation used the resolved dependencies and Java 21 compiler, not a full hosted Maven/Flutter/Docker build; no live deployment or real payment transaction was performed.
- The fresh-schema CI helper completed all 749 API smoke assertions and the five rate-limit checks using a locally assembled Spring Boot validation JAR. The separate validation package is not a substitute for the Maven build.
- Concurrent Dependabot merges introduced Springdoc 3.x (requires Spring Boot 4) and Flyway MySQL 13.x while the application is still on Spring Boot 3.5.7 and Flyway core 11.7.2. This patch restores the locally tested Springdoc 2.8.13 and Spring Boot-managed Flyway modules (both 11.7.2). Major framework upgrades require coordinated review and regression testing; Dependabot continues other updates. The merged GitHub Actions upgrades are retained.
- Flyway 11.7.2 warns that MySQL 8.4 exceeds its tested support range; the populated migration and fresh-schema checks actually ran on 8.4.13.1. Evaluate a compatible matched Flyway upgrade in a separate tested change before production approval.

## Dependency compatibility repair — 27 December 2026

The subsequent Dependabot merges upgraded Spring Boot to 3.5.16, Springdoc to 2.10.3 and React to 19.3.1, but left the declared React DOM version at 18.3.1. A clean npm install reproduced the resulting `ERESOLVE` peer dependency failure. The React and React DOM manifests and lockfile now both pin 19.3.1. Their version and security updates are grouped for review and a test checks declared versions, resolved versions, installed versions and a real renderer invocation. Do not bypass peer dependency errors with `--force` or `--legacy-peer-deps`.

The newer backend dependency releases were preserved. A checksum-verified Maven 3.9.12 and Temurin JDK 21 completed the standard `mvn verify` build and produced the executable Spring Boot JAR. The separate opt-in populated MySQL 8.4.13.1 test ran all 26 Maven tests without skips or failures. The packaged backend also passed isolated administrator provisioning and all production HTTP probes. The existing Flyway 11.7.2/MySQL 8.4 compatibility advisory remains; no live data was used.

A fresh `npm ci`, all seven web tests (including the renderer compatibility test), the Vite production build, and the npm production dependency audit passed (zero vulnerabilities reported). Hosted CI must still be rerun after the account-level runner issue has been resolved. These local checks are not an official launch, Android/iOS signing validation, real gateway processing or a full infrastructure audit.

The actual Maven-built JAR also completed the fresh-schema live API smoke suite (751 logged PASS checks) and all five authentication rate-limit checks. Browser end-to-end execution was attempted using the built Vite application and local API, but the workspace Chromium launcher lacked its browser executable. Browser regression tests remain outstanding; no browser pass is claimed.
