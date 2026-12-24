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
