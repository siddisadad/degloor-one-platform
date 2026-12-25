# DEGLOOR ONE — v1.0.0 release readiness register
**DESHMUKH TECHNOLOGIES LLP** · RC1 · 25 December 2026
**Decision: GO for isolated qualification; NO-GO for public production launch until gates are approved.**

The original twenty v1.0 specifications remain authoritative; RC1 does not imply all requirements are implemented. Do not tag/publish the final version or publish app-store builds until sign-off. The backend and web are marked 1.0.0-rc.1 and mobile 1.0.0+10 (numeric native version metadata); no official release tag is created.

| Gate | Status / required evidence | Proposed owner |
|---|---|---|
| Existing business workflows | Regression and mobile live path evidence in VALIDATION.md; add real device service/delivery/job/support coverage and business UAT | QA + product |
| Production package | Separate production API/edge images, preflight and fail-closed profile; Docker build/compose job must pass on runner and approved host | DevOps |
| Hosted CI | Previous push failed at startup before jobs began; check Actions availability, account/repo billing/runner policy with owner; require successful jobs on candidate commit | Repository owner |
| Supply chain | Dependency updates configured; full Maven/npm/mobile and container CVE scans, signed release provenance, immutable approved image digests and remediation evidence needed | Security + DevOps |
| Network and TLS | Configure real DNS, certificates, firewall, private networks, approved edge rate limits and external checks; monitor and test source-IP boundary | DevOps |
| Data | Separate DB administrator/app accounts; review least privilege and encryption, migration/backup/restore, offsite retention, measured RPO/RTO and rollback rehearsal | DBA |
| Security | Threat model, authorization/IDOR review, admin MFA, abuse controls, penetration test, secrets rotation, patch plan, incident runbook. No unresolved critical/high risks without explicit sign-off | Security |
| Performance | Measure real pilot trade flows; test search/API p95, concurrency, error rate and database load against accepted NFRs; define thresholds and alerts | QA + DevOps |
| Payments | Cash-only candidate. Real UPI/COD settlement, refunds, provider webhooks, reconciliation, tax/commercial requirements and approval required before online payment launch | Product + finance |
| Notification | In-app inbox; external push/SMS/email provider selection, consent, opt-out, privacy and outage tests required if advertised | Product |
| Mobile release | Existing Android/iOS IDs and approved keys; device matrix, accessibility, full localization, privacy disclosures, signed AAB/IPA, store review and permission approval | Mobile lead |
| Privacy and support | Confirm data map, consent, retention/deletion, customer support SLA, terms and privacy notice review, incident contact and responsible operator before pilot | Management + legal |
| Pilot / UAT | Real-world acceptance sign-off with a controlled cohort of verified Degloor businesses; capture observations and rollback criteria; no trial on genuine data without approval | Product + QA |
| Release sign-off | Named approvers, approved scope and exceptions, tested rollback/restore, go/no-go meeting and authorized publish | LLP management |

## Release sequencing
1. Restore hosted CI service; run the monorepo including the production job with synthetic data. Review all failures and commit remediation.
2. Deploy to an isolated staging host with separate secrets, trusted TLS and restricted database. Use this runbook and external monitoring.
3. Validate Android/iOS on target devices and complete signing verification. No production payment simulations, real customer fixtures or credentials in source/app builds.
4. Complete security, privacy, backup/recovery and performance gates. Agree a cash-only initial launch scope or finish payment integration.
5. Conduct pilot/UAT, review evidence and approve a final commit, immutable images and release notes. Tag v1.0.0 and publish only after explicit approval.
6. Observe service during launch and trigger controlled rollback if health, error-rate or customer-safety thresholds are breached.

All checklist entries must have an owner, evidence, decision date and approver; no blanket "completed" based on code existing. This register deliberately leaves deployment and official launch pending rather than certifying unobserved outcomes.
