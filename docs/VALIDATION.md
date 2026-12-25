# Development validation — 24 December 2026

Validated the development increment in an isolated local environment using Java 21, Maven 3.9.11, PostgreSQL 16.4, Node.js 24, and npm.

| Check | Result |
|---|---|
| Maven verify | PASS — compile, 2 unit tests, Spring Boot packaging |
| PostgreSQL startup + Flyway V1 | PASS — fresh database migration, health UP |
| Live API smoke suite | PASS — 24 HTTP checks and assertions |
| React Vite production bundle | PASS |
| Node query test | PASS |
| npm audit (including dev dependencies) | No reported vulnerabilities at execution time |
| Source documents | 20 copied byte-for-byte |
| Flutter native run/build | Not executed; Flutter SDK/platform project generation pending |
| Docker Compose full run | Not executed; native Java/PostgreSQL and web builds validated instead |
| Production security and performance | Not validated; not ready for production |

Smoke checks covered registration, successful and unsuccessful login, unauthenticated current-user access, cities, pending submissions hidden from public view, non-admin access denied, admin approval, catalogue publication, unrelated-owner modification denied, search, unpublication, refresh rotation/replay rejection and logout. The test database was disposable.

These tests validate the implemented starter workflow only, not the full 20-document product scope. GitHub CI configuration is supplied but has not yet run remotely.

## Development increment 0.2.0 — 24 December 2026

| Check | Result |
|---|---|
| Maven verify | PASS — clean output directory, compilation, two unit tests, packaged 0.2.0-SNAPSHOT |
| PostgreSQL 16.4 existing V1 upgrade | PASS — Flyway applied V2 successfully; 53 live API checks and assertions |
| PostgreSQL 16.4 fresh database | PASS — Flyway applied V1 and V2; same 53 live API checks and assertions |
| React | PASS — Node query test and Vite production build |
| Browser account flow | PASS — compiled React app served through a local test proxy, actual Chromium registration, login, profile save, address add/edit/default/delete; no page errors |
| Public data and authorization | PASS — private address ID probing denied, owner-only SKU/quantity, business ownership enforced, duplicate SKU and invalid inputs rejected |
| GitHub Actions | Workflow configured; prior run blocked by account billing lock, hosted CI not verified |
| Flutter, full Docker Compose, production security and load | Not validated; not a production launch |

Run `python3 scripts/smoke.py` with the documented disposable API stack and local admin bootstrap environment. It creates synthetic test data. The optional `scripts/browser_account_smoke.cjs` reproduces the browser account flow with Playwright installed in a separate tools environment (`PLAYWRIGHT_MODULE` can identify the module directory, `WEB_BASE` defaults to localhost:5173, `CHROME_EXECUTABLE` is optional). Install Playwright and its Chromium browser in your development environment before running this script. Do not point either script at production.

The previous 0.1.0 validation above is retained as a historical baseline. The original twenty specification files remain unchanged. New functionality does not include checkout, grouped variants, image upload or mobile profile management.

## Development increment 0.3.0 — 24 December 2026

| Check | Result |
|---|---|
| Java 21 / Maven verify (fresh target directory) | PASS — 4 unit tests, compilation and packaged 0.3.0-SNAPSHOT |
| Existing PostgreSQL 16.4 V2 database | PASS — V3 applied; 166 HTTP checks and assertions |
| Fresh PostgreSQL 16.4 database | PASS — V1, V2 and V3 applied; same 166 checks and assertions |
| React / Vite | PASS — Node test and production build |
| Actual Chromium marketplace flow | PASS — owner photo upload, public variant selection and image decode, cart quantity, cash pickup checkout, owner acceptance/preparation/readiness/completion with explicit cash confirmation, buyer sees collected payment and order status; no page errors |
| Image validation | PASS — valid PNG upload, anonymous published image, unpublish access denial, unauthorized upload/removal, malformed and oversized requests |
| Order correctness and privacy | PASS — mixed-business rejection, address ownership, immutable order address snapshot, stale quote rejection, cart and order ID isolation, owner-only transition, no skipping states, separate cash state, cancellation restores tracked units exactly once |
| Concurrent checkouts | PASS — two buyers competing for one unit produce one order and one conflict; two simultaneous identical idempotency-key requests return one order ID |
| GitHub hosted CI | Workflow configured. Previously blocked by account billing; check the hosted run separately. |
| Flutter, full Docker Compose, production security and load | Not validated; not a production launch |

Use `python3 scripts/smoke.py` against a disposable stack with bootstrap admin variables, as above; the script creates unique synthetic accounts and products and generates a one-pixel test PNG. The optional `scripts/browser_marketplace_smoke.cjs` uses Playwright (separate tooling environment, `PLAYWRIGHT_MODULE` optional), `WEB_BASE`, `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`, and optional `CHROME_EXECUTABLE`/`CHROME_ARGS_JSON`. The validated browser run served the Vite production bundle through a local same-origin API test proxy, using a locally available headless Chromium runtime. This is repeatable with a normally installed Playwright Chromium browser and the local development web/API stack. No actual payment or production customer data was used.

The twenty source specifications are unchanged. This is a marketplace development slice, not all of DEGLOOR ONE v1.0. Image object storage/multiple photos, full variant matrix, cross-business checkout, Flutter checkout, UPI integration, tax/fee/serviceability calculation, courier dispatch and security hardening are pending.

## Development increment 0.4.0 — 24 December 2026

| Check | Result |
|---|---|
| Java 21 / Maven verify from fresh target | PASS — 6 unit tests, compilation and packaged 0.4.0-SNAPSHOT |
| Existing V3 PostgreSQL 16.4 database | PASS — additive V4 migration; 292 HTTP checks and assertions with local sandbox enabled |
| Fresh PostgreSQL 16.4 database | PASS — V1 through V4 migrated; same 292 checks and assertions |
| Sandbox disabled regression | PASS — 258 HTTP checks (cash and delivery pathways); new UPI checkout and webhook return 503 |
| Web React/Vite | PASS — Node test and production build |
| Actual Chromium | PASS — courier application and admin approval, availability, configured PIN/fee, customer platform checkout, simulated failure and retry/success, seller readiness, admin assignment, assigned courier accepts/picks up/transits/completes, customer tracking and successful payment; no page errors |
| Payment integrity | PASS — simultaneous intent creates reuse pending attempt; bad, expired, oversized or mismatched-signed callback rejected; simultaneous identical success callbacks create one immutable event; modified duplicate/late events rejected; unpaid cancellation, payment retry, authorization and paid-cancellation gate |
| Delivery integrity | PASS — unavailable PIN and changed fee rejected, customer total and payment amount include confirmed fee, unapproved/wrong-access checks, decline/reassignment before acceptance, one active assignment per partner, premature pickup and seller dispatch rejected, cash confirmation, prepaid delivery, canceled job release, partner address redaction and order state synchronization |
| Hosted GitHub CI | Workflow configured with explicit CI-only sandbox values. Previous hosted run blocked by account billing; check hosted run separately. |
| Actual external provider / money / real deliveries / Flutter / full Docker deployment | Not tested or implemented as a production integration. |

Browser smoke is optional: `scripts/browser_payment_delivery_smoke.cjs` uses Playwright and a disposable local stack with sandbox enabled, admin test credentials and the same variables as the v0.3 browser test. The validated run used the compiled React bundle served through a local same-origin test proxy with headless Chromium. Test inputs, PIN-zone policy, accounts, product, payment references and addresses were synthetic; no real payment pin/device, bank/provider account or delivery operation was used. The original twenty specifications are unchanged.

The API tests run with the sandbox enabled in CI only; the application default remains disabled. The simulator is not an external payment-gateway sandbox. A selected provider, verified API contract, provider sandbox credentials supplied via a secret manager/environment, webhook endpoint configuration and reconciliation/refund design are still required. No production pilot: identity/KYC, expiry of abandoned attempts, dispatch exceptions/returns, OTP/live tracking, taxes, settlement/refunds, access/abuse hardening and performance validation remain pending.

## Development increment 0.5.0 — Local services, reviews, notifications and support

| Check | Result |
|---|---|
| Java 21 / Maven verify from fresh target | PASS — 8 unit tests, compilation and packaged 0.5.0-SNAPSHOT |
| Existing V4 PostgreSQL 16.4 database | PASS — additive V5 migration; 440 HTTP checks and assertions with local payment simulation enabled |
| Fresh PostgreSQL 16.4 database | PASS — V1 through V5 migrated; same 440 HTTP checks and assertions |
| Default payment simulation disabled | PASS — 406 HTTP checks, including marketplace and community regressions |
| React/Vite | PASS — Node test and production build |
| Actual Chromium | PASS — provider application/admin approval/availability, discovery, scheduled customer request, provider progress and customer confirmation, verified review/report/moderation, private linked complaint/admin resolution and inbox read-all; no page errors |
| Service booking and privacy | PASS — role and booking ownership isolation, idempotency, address snapshot and redaction, eligibility, legal status transitions, simultaneous overlapping acceptances produce one success and one conflict |
| Review integrity | PASS — review eligibility after completion, one review per completed transaction, public aggregate, report deduplication, moderation keep/hide and removal of hidden review from public rating |
| Notifications and support | PASS — recipient isolation, preference, read/unread, duplicate-safe events, linked complaint membership, private tickets and audited admin status transitions |
| Hosted GitHub CI | Workflow configured; previous runs were blocked by account billing. Hosted results must be checked separately. |
| Flutter, full Docker Compose, production security and load | Not validated; not a production launch |

Run `python3 scripts/smoke.py` against a disposable API stack with a local bootstrap administrator. The optional `scripts/browser_services_smoke.cjs` uses Playwright, `WEB_BASE`, `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`, and optional `PLAYWRIGHT_MODULE`, `CHROME_EXECUTABLE` and `CHROME_ARGS_JSON`. Validated in actual headless Chromium with the compiled React production bundle served through a local same-origin API proxy. Test accounts, provider names, addresses, appointment requests, reviews and complaints were synthetic; no real customer information, service fulfilment or payment was used.

The original twenty specifications remain unchanged. Provider verification is manual, service requests are not priced or paid bookings, and notifications are in-app only. External identity verification, payments and refunds, rebooking/calendar policy, notification delivery infrastructure, production content moderation, abuse controls, privacy/retention, security and performance testing remain pending.

## Development increment 0.6.0 — Jobs and employment

| Check | Result |
|---|---|
| Java 21 compilation and JUnit | PASS — all production and test sources compiled with Java 21 javac using the preceding release's unchanged runtime dependencies; 10/10 unit tests passed via JUnit Platform console |
| Maven verification/package | Not confirmed — Maven dependency resolution blocked by proxy certificate trust in this environment. The Java source was compiled independently and the real Spring Boot API executed with the same library versions. CI retains Maven verify. |
| Existing populated PostgreSQL 16.4 V5 database | PASS — Flyway added V6; previous 440-check V5 suite populated the database first; final V6 suite passed 552 HTTP checks and assertions |
| Fresh PostgreSQL 16.4 database | PASS — V1 through V6 migrated; 552 HTTP checks and assertions |
| Fresh database with payment simulation disabled | PASS — 518 HTTP checks and assertions |
| React/Vite | PASS — Node test and Vite production build |
| Actual headless Chromium | PASS — candidate profile and opted-in alert, employer submission and verification, draft submission and vacancy moderation, discovery, explicit application consent, private candidate snapshot, shortlist/interview/hire, candidate tracking and filled-vacancy removal; no page errors |
| Job integrity/privacy | PASS — hidden unapproved/removed/filled listings, no public phone or candidate IDs, private profile and snapshot, application ownership/authorization, affirmative consent, normalized retry, withdrawal redaction, admin cannot read candidate details, concurrent application replay and simultaneous hiring limited by capacity |
| Notifications and moderation | PASS — city/category opt-in match, duplicate publish replay, inbox opt-out, application updates and removal event, audited moderation implementation |
| Hosted GitHub Actions | Workflow configured; not confirmed. Prior hosted runs blocked by account billing. |
| Flutter, full Docker deployment, production security/load, actual employment | Not validated; development preview only |

Run `python3 scripts/smoke.py` against a disposable local API with bootstrap administrator and optional local payment simulation. The optional `scripts/browser_jobs_smoke.cjs` uses Playwright, `WEB_BASE`, `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`, and optional `PLAYWRIGHT_MODULE`, `CHROME_EXECUTABLE` and `CHROME_ARGS_JSON`. Browser validation used the compiled React bundle via a local same-origin API proxy and a locally available headless Chromium executable. All candidates, employers, descriptions, phone values and payments were synthetic, not real recruitment data.

The twenty original specification documents and V1–V5 migrations are unchanged. Manual employer verification, one-time vacancy approval, text-only private candidate snapshots, monthly INR salary range, same-city/category alert preference, in-app notifications and explicit application consent are development design decisions. No documents/resume upload, real identity checks, external job channels, AI screening, offer letters, candidate messaging, payroll, deletion/retention policy, or production release is included.

## Development increment 0.7.0 — Business growth and analytics

| Check | Result |
|---|---|
| Java 21 compilation / JUnit | PASS — all production/test sources compiled with javac against unchanged runtime dependencies, 13/13 unit tests passed |
| Standalone Spring Boot package | PASS — created executable 0.7.0-SNAPSHOT development JAR with freshly compiled application classes/resources and unchanged Spring Boot loader/runtime libraries; started real API and passed 661 HTTP checks/CSV assertions |
| Maven verify | Not independently confirmed — dependency retrieval was slow in the environment and the Maven verify attempt was stopped after independent source, unit, executable package and live API checks passed. CI retains normal Maven verify. |
| Existing populated V6 PostgreSQL 16.4 database | PASS — Flyway applied V7 and preserved previous totals; all 552 historical checks passed immediately after migration, then final expanded suite passed 661 checks |
| Fresh PostgreSQL 16.4 database | PASS — V1 through V7 migrated; 661 HTTP checks and assertions |
| Fresh database with payment simulation disabled | PASS — 619 HTTP checks and assertions |
| React/Vite | PASS — Node test and production build |
| Actual Chromium browser | PASS — owner created offer, admin featured product and assigned plan, public discovery, discounted cash checkout, owner completion, reconciled dashboard and CSV download, subscription display and offer removal; no page errors |
| Checkout/promotions | PASS — min basket and date eligibility, highest single offer, percentage rounding, no discount stacking, stale quote after activation/pause, order/offer snapshot, idempotent retry after pause, cash and discounted simulated payment amount, delivery fee preserved, concurrent pause versus checkout, removal terminal and cancel integrity |
| Analytics and reports | PASS — empty cohort, bounded IST range, own/admin scope and outsider denial, completed paid order cohort, gross/discount/net reconciliation, recorded cash vs simulated UPI, cancelled exclusions, unique/repeat buyer counts, campaign/product reports, four authenticated CSV types, formula-leading text escaped |
| Featured and subscription | PASS — approved/published target matching, idempotent target upsert, unpublish/pause exclusion, admin-only changes, seeded catalogue, default plan, assignment validation, preserved price snapshot and inactive plan rejection |
| Hosted GitHub Actions | Workflow configured; prior hosted run had a startup failure. Hosted execution must be checked separately. |
| Flutter, full Docker deployment, production security/load, real billing | Not validated or implemented as production integrations |

Run `python3 scripts/smoke.py` against a disposable API/database with bootstrap administrator and optional local payment simulation. Concurrent pause/checkout test permits either a valid saved discount if checkout wins the lock or a stale quote conflict if pause wins; total check count can vary slightly by branch. The optional `scripts/browser_growth_smoke.cjs` uses Playwright, `WEB_BASE`, `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`, and optional `PLAYWRIGHT_MODULE`, `CHROME_EXECUTABLE` and `CHROME_ARGS_JSON`. Browser validation used compiled React served via same-origin local API proxy. All businesses, customers, products, offers, plan reference prices and payment simulations were synthetic; no live account, charge, ad billing or actual financial statement was produced.

The original twenty specifications and V1–V6 migrations remain unchanged. V7 changes the derived order total expression only to subtract the new discount; pre-existing rows have zero discount and retained historical totals. Analytics are operational order cohorts (not accounting statements); paid tiers unpriced by default; manual assignments do not charge or gate features. External payments, refunds, production SaaS billing, marketing tracking, actual settlement, Flutter workflows, privacy/abuse policies and security/load testing remain pending.

## Development increment 0.8.0 — Administration, security and platform operations

| Check | Result |
|---|---|
| Java 21 compilation and JUnit | PASS — all production/test sources compiled with javac -parameters against unchanged dependencies; 16/16 unit tests (including fixed-window rate limit, capacity and validation tests) |
| Populated V7 PostgreSQL 16.4 migration | PASS — Flyway applied V8 and retained existing records; first expanded suite 736 checks, final executable package rerun 738 checks on the upgraded database |
| Fresh PostgreSQL 16.4 / executable 0.8.0 development JAR | PASS — clean database V1–V8 and fresh SUPER_ADMIN bootstrap; 751 HTTP/CSV checks and assertions, including delegated role grant/revoke and complaint unassignment |
| Fresh database / payment simulation disabled / executable JAR | PASS — 709 HTTP checks and assertions |
| React/Vite | PASS — Node test and production bundle |
| Actual Chromium admin workflow | PASS — operational summary, account suspension and token rejection/restoration, business hold/restore and discovery, complaint priority/assignment/resolution, public notice propagation, audit filtering; no page errors |
| Account/access controls | PASS — anonymous/outsider denial, protected self/privileged target, ordinary admin cannot grant ADMIN, role change and suspension invalidate prior access/refresh tokens, reactivation does not revive tokens, session revocation, concurrent login/suspension, operational profile protection |
| Business and moderation | PASS — nonterminal order guard, mutually exclusive suspension-vs-checkout race, discovery exclusion/restoration, proactive review hide, restoration with retained history and aggregate change |
| Settings and complaints | PASS — public notice scope, stale settings revision, invalid SLA, assignment eligibility, priority and overdue filtering, resolved complaint immutability, private reporter view and actor/entity audit queries |
| Live rate-limit contract | PASS — separate API run with 2 login attempts/min: two 401 invalid credential responses, then two 429 responses with Retry-After/no-store; spoofed X-Forwarded-For did not bypass limit, public notice remained reachable |
| Backup and recovery foundation | PASS — Bash syntax and refusal guards for absent source DB and non-recovery target; real pg_dump/pg_restore/psql binaries unavailable here, so actual archive generation/restore and recovery drill NOT validated |
| Maven and hosted GitHub Actions | Maven verify not separately completed in this environment; freshly compiled executable package assembled with the unchanged prior Spring Boot loader/runtime libraries, verified via real API; normal CI retains Maven verify and adds dedicated live rate-limit test. Hosted CI must be checked separately. |
| Flutter, full Docker deployment, production hardening, real payments/billing | Not validated/implemented as production integrations |

All API and browser fixtures were synthetic and local. Run `python3 scripts/smoke.py` against a disposable API, bootstrap ADMIN or explicitly new SUPER_ADMIN for delegation checks; the number of checks varies slightly according to race outcomes and role/payment mode. `scripts/rate_limit_smoke.py` is a separate fresh process configured APP_RATE_LIMIT_AUTH_PER_MINUTE=2, not the normal regression quota. `scripts/browser_admin_smoke.cjs` uses Playwright, WEB_BASE, APP_ADMIN_EMAIL, APP_ADMIN_PASSWORD, optional PLAYWRIGHT_MODULE, CHROME_EXECUTABLE and CHROME_ARGS_JSON; browser test ran through compiled React with a same-origin local API proxy.

Original 20 requirement documents and V1–V7 migrations are unchanged. V8 adds complaint triage and settings, audit indexes and supported business/review states. Conservative account suspension, no online SUPER_ADMIN grant, current-time SLA, process-local throttles, admin-only read-only log access, and manual isolated recovery scripts are deliberate development decisions; no production security certification, comprehensive forensic logs, automatic backup or actual disaster recovery validation.

## Development increment 0.9.0 — Mobile applications and end-to-end integration

| Check | Result |
|---|---|
| Flutter/Dart dependencies | PASS — resolved pinned lockfile using verified package hashes (Flutter 3.50.4 / Dart 3.14.4) |
| Dart analyzer | PASS — zero issues |
| Automated Flutter tests | PASS — 11 mock HTTP/widget tests; 1 opt-in live test skipped in default run |
| Real API integration | PASS — Flutter client against the v0.8 executable API and fresh PostgreSQL 16.16, then repeated after fixing cash DTO handling against the populated disposable database |
| Live workflow | PASS — customer/owner registration, admin verification, product creation/search, private default address, quote-based cash pickup, outsider denial, owner acceptance/preparation/ready/completed with explicit cash acknowledgement, review, notification read-all |
| Mobile auth/retries | PASS (mock client) — public bearer exclusion, request path validation, coalesced token refresh, rejected refresh, late signed-out response, checkout and service retry stability, stale quote handling |
| Order status policy | PASS (unit) — persisted cash method variants, UPI success requirement, seller/courier dispatch boundary |
| Public widget UI | PASS — public discovery, private cart login requirement and Marathi locale selection |
| Native builds and device tests | NOT RUN — Android SDK and Xcode not available locally. Android debug build added to hosted CI. iOS build, signing, device tests and storefront acceptance pending. |
| Hosted GitHub Actions | Workflow definition updated; hosted execution must be checked separately. |
| Other mobile workflows | Implemented against existing APIs but not comprehensively validated on real devices or with full live end-to-end tests; service, courier, job, UPI and support flows require additional E2E coverage. |

All live data was synthetic and isolated. No actual payment was taken, no store package released, and no production credentials used. The backend/web remain v0.8.0-compatible. No original requirement or migration file changed. Session state is in memory, app identifiers and icons are provisional, localization is partial, and advanced administration/employer features remain web-based. Native security, accessibility, performance, distribution and privacy requirements remain release gates.

## Version 1.0.0 release candidate 1 — 25 December 2026

Candidate qualification performed using disposable synthetic data and local endpoints, not a public production server.

| Check | Result |
|---|---|
| Java 21 compilation / JUnit | PASS — all main/test sources compiled with Java 21 compiler module and existing runtime library versions; 22/22 tests passed (6 added production configuration and proxy tests). Maven verify not separately run here; normal Maven build remains in CI. |
| Fresh PostgreSQL 16.16 role initialization | PASS — actual 01-app-role.sh with PostgreSQL client; restricted application role, privileges checked before Flyway, V1–V8 applied; privileged role refused before schema changes. |
| Production startup gates | PASS — sandbox startup rejected; no initial admin rejected before readiness; isolated loopback-only admin provisioning and serving process without bootstrap credentials succeeded. |
| Production API full regression | PASS — first production-profile run 709 PASS HTTP/assertion lines; final RC run on fresh restricted-role database 711 PASS lines. Race-dependent branch counts may vary. Payment simulation disabled. |
| Read-only production probe | PASS — readiness UP, public notice, anonymous user/admin denial, correlated error trace ID, no-store and disabled sandbox webhook. |
| Verified Caddy 2.10.2 configuration and local TLS | PASS — configuration validation; locally adapted binding/path and internal test CA; HTTPS SPA, healthz, blocked actuator, security headers, body limit, spoofed client-address headers overwritten and 2-attempt login throttling. Public DNS/ACME and container networking not tested. |
| Backup and isolated recovery | PASS — initial PostgreSQL 17 client restore to 16 failed on unsupported session setting; added same-major client/server/archive guard; matching v16.16 tools created checksum-verified dump and restored to fresh recovery_rc1_v16. All 8 Flyway history entries retained and source/recovery counts matched across users, businesses, products, orders, payments, reviews and audit logs. Nonempty recovery target refused; mismatched client now refuses before archive creation. |
| Web React production bundle | PASS — Node unit test and Vite build. npm audit --omit=dev reported 0 vulnerabilities at execution; this is not a comprehensive dependency or image security scan. |
| Flutter | PASS — lockfile package verification, Dart analyze zero issues; 11/11 unit/widget tests with opt-in live test skipped in default run. Explicit live Flutter-client test against final production-profile API passed registration, verification, discovery, checkout, fulfillment, review and notifications. |
| Deployment/configuration tooling | PASS — 4/4 preflight Python unit tests, YAML parsed, Bash syntax, production Caddyfile validated. Docker/Compose binaries unavailable locally: full container image build/compose network run pending; added disposable production CI job. |
| Hosted CI, native packaging, production deployment | Previous v0.9.0 hosted run reported startup_failure with no jobs; RC workflow updated, hosted execution must be verified independently. Android SDK/Xcode/device tests and signed AAB/IPA remain pending. Real host/domain/certificate, provider credentials, security/load/privacy reviews and UAT/sign-off are not supplied or verified. |

Versions: backend/web 1.0.0-rc.1, mobile 1.0.0+10, original 20 documents and Flyway V1–V8 unchanged. The tested executable JAR was assembled from freshly compiled RC classes/resources and unchanged prior Boot loader/library bytes; it is not a Maven-generated release artifact. No real personal data, payment, store package or production host was used. Public launch remains **NO-GO pending release gates** in RELEASE_READINESS.md.
