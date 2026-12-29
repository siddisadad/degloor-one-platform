# DEGLOOR ONE
**Everything Local. One App.** — Deshmukh Technologies LLP

Single product monorepo, based on the twenty DEGLOOR ONE v1.0 specification documents. This is Version 1.0.0 release candidate 1 (production-readiness and deployment foundation), not an official public launch. API contracts and original specifications are preserved; native application version metadata is 1.0.0+10.

## Start developing

Install Git, Java 21 + Maven 3.9, Node.js 22.12+, Flutter SDK and MySQL 8.4. Use a dedicated local MySQL account (never root for the API). As a local DBA, create the database and grant privileges on that database only; replace the placeholder password before running:

```sql
CREATE DATABASE degloorone CHARACTER SET utf8mb4;
CREATE USER 'degloorone'@'localhost' IDENTIFIED BY 'REPLACE_WITH_LOCAL_SECRET';
GRANT ALL PRIVILEGES ON degloorone.* TO 'degloorone'@'localhost';
```

Set environment variables in the **same PowerShell terminal** that starts Spring Boot. Copying `.env.example` alone does not load variables into Spring.

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://localhost:3306/degloorone?useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true'
$env:SPRING_DATASOURCE_USERNAME = 'degloorone'
$env:SPRING_DATASOURCE_PASSWORD = Read-Host 'Local database password'
$env:APP_DEMO_DATA_ENABLED = 'false'
# Optional first-time test admin: set APP_ADMIN_EMAIL, APP_ADMIN_PASSWORD, APP_ADMIN_ROLE=SUPER_ADMIN.
cd backend
mvn spring-boot:run

# In another terminal, from the repository root:
cd web
npm ci
npm run dev
```

The bootstrap refuses to elevate an existing non-admin account. Remove bootstrap environment variables after initial provisioning. Do not commit credentials. If you already ran the PostgreSQL version, do **not** point MySQL at a PostgreSQL data directory or edit Flyway history; use a reviewed, separately tested data migration. Existing MySQL V1–V10 databases upgrade through V11–V12. Back up before upgrading; invalid or duplicate legacy rows must be reviewed rather than deleted automatically.

Web app: http://localhost:5173 · API base: http://localhost:8080/api/v1 · Swagger UI: http://localhost:8080/swagger-ui.html · Health: http://localhost:8080/actuator/health. OpenAPI JSON is at http://localhost:8080/v3/api-docs. Swagger UI and OpenAPI are disabled in the production profile.

**Interactive API documentation:** open [Swagger UI](http://localhost:8080/swagger-ui.html) after starting the backend and MySQL. Select one of the eight API modules. In **Authentication & account**, execute `POST /api/v1/auth/login` with a local test account, copy only `accessToken`, and paste it into **Authorize** without the bearer prefix. Test `GET /api/v1/users/me` to confirm access. The full OpenAPI document is also available as [JSON](http://localhost:8080/v3/api-docs) or [YAML](http://localhost:8080/v3/api-docs.yaml). Use synthetic data; avoid exposing a development backend to the public internet. Production serves neither Swagger nor OpenAPI, including at the HTTPS edge.


### First end-to-end workflow

1. Register a customer account and sign in on the web app.
2. Open For businesses, submit your business; it remains pending and hidden from public discovery.
3. Sign out, then sign in with the distinct locally provisioned administrator. Open Admin, review and approve the test business.
4. Sign back in as the owner, add a catalogue product, mark it published.
5. Explore or search public listings on web and Flutter; only approved businesses and published products appear.
6. Use the Admin queue to reject or request changes with a note; owners can edit and resubmit pending/rejected/changes-requested submissions.

No real business, identity, or payment data is seeded. Labeled demo listings are opt-in at initial V10 migration only and prohibited in production. The Degloor city entry is the initial location. Never enter real personal data into the development preview.

## New in v0.2.0

- Customers can edit their display name and maintain a private address book with a single default address.
- Verified businesses can update public contact details, opening-hours text, and descriptions. Changes to the verified business identity still require a future re-verification workflow.
- Catalogue management now supports per-business unique SKUs, variant labels and optional quantity-based availability. Quantities and SKUs are owner-only; the public catalogue shows stock status.
- Flyway V2 upgrades the original database without dropping existing data. See [docs/API.md](docs/API.md) and [docs/IMPLEMENTATION.md](docs/IMPLEMENTATION.md).

## New in v0.3.0 — Marketplace and orders

- Link variant listings by a shared variant group within a business. Upload one JPEG/PNG image per variant or product (owner-only, validated and re-encoded, up to 2 MB).
- A signed-in customer can add products to a single-business cart, adjust/remove quantities and review the current subtotal.
- Choose pickup or business-managed delivery using your own saved same-city address, then place a cash order. Checkout validates the current quote and locks tracked stock; an identical idempotency-key retry returns the existing order.
- Customers view their order history and may cancel before acceptance. Approved business owners see their own order dashboard, progress orders through permitted states and explicitly confirm cash collection when completing an order. Cancelling a reservable order restores tracked stock once.
- V3 is an additive migration for products, images, carts, orders, payment state and order history.

Try the complete flow with **synthetic local test data only**: owner builds and publishes a catalogue, a separate customer adds a variant to the cart, chooses delivery or pickup, places a cash order, then the owner progresses it to completion. No payment is processed by the application. The subtotal is merchandise-only; taxes, delivery fees, actual serviceability and partner assignments are not calculated.

## New in v0.4.0 — Payment and delivery

- Opt-in **local UPI payment sandbox** with a server-calculated INR amount, attempts, fake success/failure, HMAC-signed callback verification, immutable event and reference records, idempotency, retry and read-only admin ledger. This is not an integration with an external UPI provider and never transfers funds.
- Keep cash on pickup, cash on business delivery and cash on platform delivery. Configure a city/PIN delivery zone and flat fee through Operations. Checkout validates same-city address ownership, active zone and quoted fee; the order snapshots merchandise subtotal, delivery fee and final total.
- Sign in as a customer and open Deliver to submit a partner profile. Admin verifies it; approved courier can toggle availability. From Operations, admin assigns an available, approved same-city courier to an accepted order. Courier accepts/declines, picks up after the business marks READY, marks in transit and confirms delivery. Customer sees tracking; cash collection is confirmed only for cash orders. Platform-order dispatch/completion cannot be performed by a seller.
- V4 adds payment attempts/immutable events, partner verification, delivery zones, assignments and delivery history without dropping V3 cash order data.

### Enable the simulator (local development only)

Leave `APP_PAYMENT_SANDBOX_ENABLED=false` unless testing. To test, set it to `true` and set `APP_PAYMENT_SANDBOX_SECRET` to a fresh random secret of at least 32 bytes in your local environment or untracked `.env`. Never use a real UPI PIN, bank account or gateway secret. The customer starts a sandbox attempt from order detail, then explicitly simulates success or failure. The signed webhook is limited to this local gateway. No live provider account is needed. The sandbox must never be enabled in a public deployment.

For platform delivery, use **Operations → Delivery zones** to configure a synthetic test PIN and fee; approve a synthetic delivery partner, have that user go available, then place a platform order. A buyer's address must match an active configured PIN and the business city. Business-delivery and pickup continue without a separately calculated delivery fee. Paid sandbox cancellation is blocked pending refunds; unpaid orders can be cancelled according to the lifecycle. No tax, live GPS, distance calculation or actual delivery/payment service is involved.

## New in v0.5.0 — Local services, reviews and support

- Discover verified service providers by city, service category, availability, minimum displayed rating and query. Seeded categories are generic service types, not real provider data; admin can maintain them in **Operations → Services & support**.
- Authenticated customers may register one provider profile with multiple categories and private contact number; admin approves/rejects, approved providers toggle availability and receive scheduled requests. Exact addresses are private until provider acceptance and hidden from the provider after terminal states.
- Request an appointment using a same-city saved address, preferred start in IST and duration (30–240 minutes). A provider accepts/declines, starts the work and marks it finished; the customer confirms completion. Transactional acceptance rejects overlapping accepted appointments. This is a booking request, not a live appointment guarantee, dispatch or service payment.
- Completed orders and customer-confirmed services are eligible for one verified review each. Public ratings expose no order, customer or service-request identifiers; users can report a review and administrators can keep or hide it with an audited note. Hidden reviews are excluded from public counts and ratings.
- Durable, private in-app notifications for new marketplace, payment, delivery, service, verification, review and complaint events; unread count, read/mark-all and an opt-out preference for future notifications. No external channels are connected.
- Private general/order/service-linked support tickets with admin response and status history; linked tickets require transaction membership. Operations shows service counts, provider verification, review reports and complaints.

V5 is additive and preserves V1–V4 data. Use only synthetic local test accounts and addresses. Service prices, payment, refunds, mandatory KYC, real dispatch, push/SMS/email, advanced availability calendars and production moderation/retention are future work.

## New in v0.6.0 — Jobs and employment

- Browse approved, open vacancies by city, category, employment type and keyword, or discover them in universal search. Job listings have an IST application deadline, a number of openings and an optional disclosed monthly INR salary range.
- Sign in and create a private job seeker profile with contact, skills, education, experience and optional city/category-based job alerts. An employer gets a snapshot only when a candidate explicitly consents and applies; there is no public candidate directory.
- Submit a separate employer profile for manual admin verification. Approved employers create or edit drafts, submit vacancies for approval, and close them. Administrators publish/reject pending jobs or remove published jobs in **Operations → Jobs & employment**.
- Candidates submit one application per vacancy and track history. Employers shortlist, mark interview, hire or reject; candidates can withdraw before a terminal decision. Withdrawn candidate details are redacted from subsequent employer reads. Vacancy-row locking prevents concurrent hires from exceeding available positions; filled, expired and closed jobs stop accepting new applications.
- Job alerts and application updates arrive in the existing in-app inbox and respect notification preferences. V6 is additive; the original specifications and V1–V5 remain unchanged.

Test with synthetic accounts only: candidate saves a profile and enables alerts, employer submits profile, admin approves employer, employer saves/submits vacancy, admin publishes, candidate applies, employer shortlists/interviews/hires and candidate checks application history. No actual recruitment, employer KYC, resume upload, messaging, interview scheduling, offer letters, payroll, external notifications or automatic candidate screening are provided.

## New in v0.7.0 — Business growth and analytics

- Approved business owners now have a **Business growth dashboard**: IST date-range order cohorts, completed paid orders, gross/discount/net merchandise, delivery fees, average basket, recorded cash and simulated UPI separated, unique/repeat completed-order buyers, daily trends, top product snapshots and campaign performance. No visitor tracking, profit, settlement or actual revenue claims.
- Create scheduled business-wide percentage or fixed INR basket offers with minimum merchandise spend. Checkout automatically applies the single highest eligible discount (no stacking); offer changes/expiry produce a stale-quote conflict when the selected discount changes. Product prices and delivery fees are not altered. Order/payment totals and offer snapshots are persisted transactionally. Owners pause/resume, administrators remove offers; existing orders remain unchanged.
- **Offers** navigation and discover/business pages show live promotions. Explicitly labelled, scheduled admin-managed featured business and product placements remain visible only while eligible (approved business, published product). No paid ranking, advertising billing or impression tracking.
- Subscription foundation: Free, Growth and Pro plan catalogue, optional monthly INR reference price, manual administrative date-bounded assignment and owner view. Proposed paid tiers are initially unpriced. No purchase, payment, recurring billing, auto-renewal or feature gating.
- **Operations → Business growth** contains platform-wide analytics, campaign moderation, featured placement scheduling and plan administration. Authenticated owners/admins can export aggregate daily, product and campaign CSVs; admin can additionally export business performance.
- V7 preserves prior migrations and orders, adds discount snapshots, promotion/plan tables, and recomputes the derived total expression (historical orders have zero discounts). Run only with synthetic test data.

## New in v0.8.0 — Administration, security and platform operations

- Sign in as an administrator and open **Operations → Administration & security**. The workspace now includes operational counts, database connectivity, process uptime, expired-session cleanup and a process-local rate-limit counter, alongside the existing specialist queues.
- Search users by email/name, role and access status. Suspend eligible customer accounts (restricted when open commerce/service/recruitment work or operational business/provider/courier/employer profiles exist), restore access, or revoke all sessions. No account deletion or arbitrary business-role grants. Only a super administrator may grant/revoke the ADMIN role; self-modification and changes to SUPER_ADMIN accounts are forbidden. Role/access changes revoke prior sessions.
- Browse all business verification statuses and suspend/restore approved listings with a reason. Suspension is blocked while orders are open; hidden businesses and related products, offers and featured listings disappear from discovery. Existing history is preserved. Pending/rejected listings remain in the existing verification workflow.
- Triage complaints by priority, active administrator assignment and overdue status calculated from creation time and configurable SLA hours; resolve via existing private complaint history. Browse all reviews, proactively hide or restore with a moderation note. Admins cannot act on their own business/reviews/complaints.
- Filter logged actions by actor, entity and action. Set a public service notice and complaint SLA with revision checks. No anonymous administrative access, independent administrator self-promotion, automatic SLA refund, or comprehensive forensic request logs.
- API per-address fixed-window throttling uses bounded local memory and separate authentication endpoint buckets. Defaults: 1,200 general API requests/minute and 60 requests/minute for each authentication endpoint per peer IP, configurable by environment. These are local development defaults, not production-scale policy. See [operations runbook](docs/OPERATIONS.md) for gateway/shared rate limits, provisioning and backup/restore foundations.
- V8 preserves V1–V7 migration files and previous rows; extends permitted business/review states, adds complaint triage metadata, platform settings and indexes. Original twenty requirements remain unchanged.

## New in v0.9.0 — Mobile applications and end-to-end integration

- Single Flutter client with committed Android/iOS project structure, native launcher assets and role-aware navigation.
- Public discovery: city, searches, verified businesses, products, local services, jobs, offers and featured placements; partial English/Hindi/Marathi interface localization.
- Customer account, address book, cart, quote-based checkout, cash on pickup/delivery, optional UPI simulation, order tracking, reviews, support tickets, notifications and preferences.
- Business onboarding and catalogue/order management, service-provider application/availability/booking workflow, courier application/availability/assigned deliveries and job seeker profile/applications.
- Real v0.8 API integration; session rotation, in-memory token handling, authenticated routes, request timeouts, retry-safe checkout/service requests and server-authoritative access checks. Release client requires HTTPS.
- Flutter analyzer, automated widget/client tests, and an opt-in integration test against a disposable real API and MySQL. CI definition includes the mobile tests and live API test.
- Native-device builds, release signing, existing store app identifiers, complete localization, GPS/OTP, push notifications, real payment integration and production security testing remain release gates. Advanced administrative and employer operations stay on the web client. No schema or backend contract change.

See [mobile setup](mobile/README.md) and [validation](docs/VALIDATION.md) for the verified scope.

## New in v1.0.0 — Production readiness, deployment and official launch (RC1)

- Production deployment packaging is not included in this repository; deployment requires separately provisioned infrastructure and release review.
- Fail-closed production configuration: no payment simulation or persistent bootstrap credentials, strict HTTPS origin, explicit direct trusted proxy, independent restricted database role, Flyway clean disabled and readiness only after valid initial administrator.
- Separate loopback-only, transactional one-time SUPER_ADMIN provisioning, then a normal serving process with no bootstrap secrets. Server-side request correlation, privacy-minimizing status/latency logs, API no-store, readiness/liveness, edge security headers and request limits.
- CI validates backend, web and mobile builds and tests. Production deployment packaging and deployment-specific CI are not maintained here; no automatic production publishing is configured.
- Version 1.0.0 RC1 is a **launch candidate**. Read [release gates](docs/RELEASE_READINESS.md). Do not publish until infrastructure, TLS, backup/restore, device signing and device tests, UAT, security/privacy and approval gates are satisfied. Cash-only is the current production-safe checkout scope; live digital payments and push notifications remain gated.

## Repository structure

```
backend/                Java 21, Spring Boot modular monolith, Flyway
web/                    React + Vite, customer / business / admin experiences
mobile/                 Flutter mobile client and Android/iOS projects
backend/src/main/resources/db/migration/  MySQL versioned schema
docs/specifications/     20 original v1.0 source documents
docs/                   implementation scope, API contracts, production runbooks
scripts/                smoke and regression tests
.github/workflows/      CI build, tests and analysis
```

## Verification and development status

See [docs/IMPLEMENTATION.md](docs/IMPLEMENTATION.md) and [docs/API.md](docs/API.md). Run `mvn -f backend/pom.xml verify` and `cd web && npm test && npm run build`. Against a locally running API connected to a disposable database, export `APP_ADMIN_EMAIL` and `APP_ADMIN_PASSWORD` from your local `.env` safely, then `python3 scripts/smoke.py`. The smoke test deliberately creates test users and listings; do not run against a live environment. CI does these checks automatically once GitHub Actions executes.

This development increment implements cart, orders, manual cash recording, the opt-in local payment sandbox, platform delivery coordination, local service requests, verified reviews, in-app notifications, support, employment, promotions and business analytics. No live online payment processing, live courier service, refunds, service payments, paid subscription billing or external notification channels are implemented. Do not deploy it publicly. Before a pilot, implement rate limits, account recovery/email verification, secure client token persistence, admin MFA, session cleanup, telemetry, privacy policy, TLS, dependency scanning, and security/load testing. See the documentation for details.

## MySQL release-candidate remediation

See [deployment and recovery instructions](docs/MYSQL_RELEASE_READINESS.md). This is not a production launch approval.
