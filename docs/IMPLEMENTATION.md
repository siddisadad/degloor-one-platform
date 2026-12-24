# Implementation increment 0.3.0

## Source traceability

| Scope | Source requirements | Implementation status |
|---|---|---|
| Foundation | DR-001–004, FR-001–003, US-001, NFR-031/032 | Registration, login, opaque bearer token, rotating refresh, logout, role checks, GET/PUT /users/me and private address book CRUD/defaults; verification/recovery and rate limits pending |
| Discovery | DR-010–012, DR-020–021, FR-030/031, US-002 | City, category, query and pagination; approved businesses/published products only; service search and proximity/rating filters pending |
| Business | DR-030–033, DR-080, FR-010–012, US-020/040 | Submit, own listing, resubmit, admin review and audit; public description, contact and descriptive hours edits for approved owners; document upload and verified-identity revision workflow pending |
| Catalogue | DR-040–045, DR-081, FR-020–022, US-003/021 | Owner-only create/update/unpublish, price, category, stock/publish flag, optional SKUs and quantity, variant grouping, validated single-image upload and quantity reservation at checkout |
| Orders | FR-040–044, US-004, TC-007/008 | Single-business cart, transactional stock and price validation, idempotent order creation, customer history, approved owner lifecycle, cancellation and stock restoration |
| Cash payment | 12_PAYMENT_SPECIFICATION, US-004 | Separate cash payment state for delivery or pickup; UPI/provider/webhook/refund integration pending |
| Security | 11_SECURITY, NFR-030–034 | BCrypt, random hashed tokens, ownership and role checks, no default admin, audit decision, parameterized queries; production safeguards pending |
| UI | 07_UI_UX, 08_SYSTEM_ARCHITECTURE | React discovery, account, marketplace checkout and owner order dashboard, admin portal and Flutter discovery source; mobile full app shell and worker app pending |
| Quality | 19_TEST_STRATEGY, 20_TEST_CASES | Automated unit tests and Python API smoke test for TC-001–006/015/016; API regression suite extends TC-007/008, price/stock conflicts, concurrent retries, image validation and owner/customer isolation; see VALIDATION.md |

## Design decisions requiring product confirmation
- Separate private monorepo for the modular redesign, not a change to the existing legacy repo.
- Java 21 / Spring Boot 3.5.7, React 18 / Vite 8, Flutter, PostgreSQL 16, Flyway. Pin/upgrade dependencies after actual vulnerability scans and lockfile generation.
- Accounts register as CUSTOMER. Approval of a business adds BUSINESS_OWNER; resource access depends on actual ownership AND approved state, never on request role fields. Staff and other role flows are future work.
- Local administrator provisioned from environment only on first startup; does not elevate existing non-admin accounts. Provisioning is a local development mechanism, not an operational admin invite flow.
- Short-lived 15-minute opaque access tokens and 7-day rotating refresh token stored hashed in DB; React holds session in RAM and currently requires re-login when access expires. A secure client refresh story is pending. Refresh reuse is rejected, but full refresh-family revocation and cleanup are not implemented.
- Catalogue delete is unpublish, preserving entity identity for later order history. Approved business identity revisions are deliberately blocked pending a re-verification policy. An approved owner may update public description, contact phone and descriptive opening hours; the change is audited.
- Public business submission includes a public address; document-backed verification is a future increment. An approved badge here means a local test administrator approved the submission, not real-world due diligence.
- Initial search is case-insensitive substring search with city/category filtering; index optimization, ranking, language support and location distance pending.
- MVP should remain single-city initially. Database uses city scoping; full countries/states/districts/areas hierarchy is pending.

## Development roadmap

| Increment | Deliverables | Exit criteria |
|---|---|---|
| 0.1 | Repo, identity, onboarding, catalogue, public discovery | Build + PostgreSQL smoke pass; approval gating and owner checks |
| 0.2 | Customer address/profile, approved business contact/hours, SKU and quantity, labelled variants, owner catalogue counts | V1-to-V2 migration, private address ownership/default checks, business/product authorization and regression smoke |
| Hardening track | Secure account recovery, auth abuse controls and mobile auth | Security and owner/role tests; Flutter analysis/build |
| 0.3 | Image upload, grouped variants, cart, pickup/business delivery, cash order state machine, price revalidation and idempotency | Transactional checkout, stock/concurrency and authorization tests |
| 0.4 | Verified UPI provider integration, webhook reconciliation, delivery assignment | Provider sandbox tests and retry/idempotency checks |
| 0.5 | Service profiles/requests, reviews, notifications, complaints | End-to-end test suite and operational admin workflow |
| Pilot | Accessibility/localization, UAT, observability, privacy, security, load, deployment | No P0/P1 blockers; documented pilot approval |

Jobs, full delivery partner app, business SaaS, AI-assisted search and multi-city rollout follow validated adoption and clear requirements. Do not treat this proposed schedule as committed dates.


## v0.2.0 historical design decisions
- `V2__profiles_and_inventory.sql` is additive and leaves V1 unchanged. An address belongs to the authenticated user; user-row locking and a partial unique index serialize default selection. No customer address data appears in public or business endpoints.
- Saved addresses require a 10-digit Indian mobile number and six-digit PIN, with city selected from supported cities. PIN/city consistency and serviceability will be validated at checkout in a later increment.
- Public hours use descriptive text; structured schedules, timezone and holiday exceptions are deferred. Updating public contact, description or hours does not change verified identity fields.
- SKU is optional and unique per business, case-insensitive. A variant label represents a separate listing, not a grouped multi-variant catalogue model. Quantity mode is optional; manual stock is retained for legacy products. Stock counts are not reserved or deducted yet as no checkout exists.
- Exact quantities and internal SKUs are excluded from public catalogue/search data. Catalogue dashboard counts represent the actual returned owner products, not invented sales metrics.
- Mobile remains the Flutter discovery starter; account, address and owner editor UI changes are React-only. Cart, purchases and delivery remain future increments.

## v0.3.0 design decisions

- **Single-business cart:** mixed-business checkout is rejected with a conflict; a customer can remove items and shop elsewhere. Limit 50 distinct products and 99 units per product. Quantity is checked at cart mutation and checkout, but the cart itself does not reserve inventory.
- **Grouped variants:** a case-insensitive group name is shared by separate product records of one business; each group has distinct variant labels, SKU, price, image and inventory. React groups the variants returned by the current catalogue/search page. This is not a normalized cross-page product-family/options API; full matrix options and pagination UX are future work.
- **Images:** one image per product row, PostgreSQL bytea for this limited preview (max 2 MiB; JPEG/PNG dimensions bounded; re-encoded without original metadata). Only verified, published products have public images. Object storage, CDN, multiple images and operational moderation are deferred.
- **Atomic checkout:** user row lock serializes cart/address mutations and checkout retries; product row locks in identifier order serialize tracked inventory deductions/restoration. Server recomputes quote from current line identity, price, quantity, name and variant label. Checkout snapshots product name/price/quantity, business and customer display names, and a same-city delivery address. A unique per-customer UUID idempotency key plus request fingerprint prevent duplicate order creation. A failed validation leaves order, stock, payment and cart unchanged.
- **Tracked vs manual stock:** tracked quantities are deducted once on checkout and restored once on cancellation. Outstanding tracked reservations prevent switching to manual mode or increasing available stock beyond restoration capacity. For legacy manual-stock listings, sellers must confirm actual availability; there is no numeric reservation. No external inventory synchronization.
- **Fulfillment:** business-managed delivery or pickup, with same-city address ownership validation. No distance zones, live serviceability, delivery partner assignment, proof of delivery, taxes or delivery charge logic. No automated dispatch. Cash payment is manually confirmed by owner at completion, not verified by a bank or provider.
- **Lifecycle:** PLACED → ACCEPTED → PREPARING → READY → (OUT_FOR_DELIVERY for delivery) → COMPLETED. Customer may cancel only while PLACED. Owner may cancel through READY, not after dispatch. CANCELLED and COMPLETED are terminal. Repeating the same valid status is idempotent; status history records actor and timestamp. Separate cash payment status is PENDING, COLLECTED or CANCELLED. No refunds/returns workflow yet.
- **Privacy:** order data is restricted to that customer or the corresponding approved business owner. Delivery address is snapshotted only for the specific order; it is not exposed in list responses. Production retention, redaction, access audit and privacy controls remain required.
- **Scope:** React only for new marketplace UI; Flutter remains discovery starter. Online payments, business staff delegation, taxes/fees, delivery zones, notifications, production security (abuse/rate limits, MFA, session handling), load testing and operational pilot approval are pending.
