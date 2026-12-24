# Implementation increment 0.1.0

## Source traceability

| Scope | Source requirements | Implementation status |
|---|---|---|
| Foundation | DR-001, FR-001–003, US-001, NFR-031/032 | Registration, login, opaque bearer token, rotating refresh, logout, role checks, basic GET /users/me; verification/recovery, profile edits, address management and rate limits pending |
| Discovery | DR-010–012, DR-020–021, FR-030/031, US-002 | City, category, query and pagination; approved businesses/published products only; service search and proximity/rating filters pending |
| Business | DR-030–032, FR-010–012, US-020/040 | Submit, own listing, resubmit, admin review and audit; document upload, hours, contact, approved-profile revision workflow pending |
| Catalogue | DR-040–044, FR-020–022, US-003/021 | Owner-only create/update/unpublish, price, category, basic stock/publish flag; images, variants and stock counts pending |
| Security | 11_SECURITY, NFR-030–034 | BCrypt, random hashed tokens, ownership and role checks, no default admin, audit decision, parameterized queries; production safeguards pending |
| UI | 07_UI_UX, 08_SYSTEM_ARCHITECTURE | React customer discovery, basic business/admin portals and Flutter discovery source; mobile full app shell and worker app pending |
| Quality | 19_TEST_STRATEGY, 20_TEST_CASES | Automated unit tests and Python API smoke test for TC-001–006/015/016; performance, accessibility and full E2E/UI tests pending |

## Design decisions requiring product confirmation
- Separate private monorepo for the modular redesign, not a change to the existing legacy repo.
- Java 21 / Spring Boot 3.5.7, React 18 / Vite 8, Flutter, PostgreSQL 16, Flyway. Pin/upgrade dependencies after actual vulnerability scans and lockfile generation.
- Accounts register as CUSTOMER. Approval of a business adds BUSINESS_OWNER; resource access depends on actual ownership AND approved state, never on request role fields. Staff and other role flows are future work.
- Local administrator provisioned from environment only on first startup; does not elevate existing non-admin accounts. Provisioning is a local development mechanism, not an operational admin invite flow.
- Short-lived 15-minute opaque access tokens and 7-day rotating refresh token stored hashed in DB; React holds session in RAM and currently requires re-login when access expires. A secure client refresh story is pending. Refresh reuse is rejected, but full refresh-family revocation and cleanup are not implemented.
- Catalogue delete is unpublish, preserving entity identity for later order history. Approved business revisions are deliberately blocked pending a re-verification policy.
- Public business submission includes a public address; document-backed verification is a future increment. An approved badge here means a local test administrator approved the submission, not real-world due diligence.
- Initial search is case-insensitive substring search with city/category filtering; index optimization, ranking, language support and location distance pending.
- MVP should remain single-city initially. Database uses city scoping; full countries/states/districts/areas hierarchy is pending.

## Development roadmap

| Increment | Deliverables | Exit criteria |
|---|---|---|
| 0.1 | Repo, identity, onboarding, catalogue, public discovery | Build + PostgreSQL smoke pass; approval gating and owner checks |
| 0.2 | Address/profile, business hours, images, secure account recovery, auth abuse controls | Security and owner/role tests; mobile auth |
| 0.3 | Cart, pickup, COD order state machine, price revalidation and idempotency | Transactional checkout and authorization tests |
| 0.4 | Verified UPI provider integration, webhook reconciliation, delivery assignment | Provider sandbox tests and retry/idempotency checks |
| 0.5 | Service profiles/requests, reviews, notifications, complaints | End-to-end test suite and operational admin workflow |
| Pilot | Accessibility/localization, UAT, observability, privacy, security, load, deployment | No P0/P1 blockers; documented pilot approval |

Jobs, full delivery partner app, business SaaS, AI-assisted search and multi-city rollout follow validated adoption and clear requirements. Do not treat this proposed schedule as committed dates.
