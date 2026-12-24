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
