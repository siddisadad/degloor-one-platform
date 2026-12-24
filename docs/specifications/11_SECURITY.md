# Security Design Document
## DEGLOOR ONE v1.0

## Threat Areas
- Account takeover
- Broken object-level authorization
- Fraudulent businesses/workers
- Payment tampering
- API abuse
- Injection
- Data leakage
- Malicious file uploads
- Admin compromise

## Controls
- TLS
- Strong password hashing
- Short-lived access tokens + secure refresh strategy
- RBAC + ownership checks
- Input validation
- Parameterized queries/ORM
- Rate limiting
- Secure headers
- File validation
- Malware scanning where appropriate
- Secrets manager
- Audit logs
- Dependency/security scanning

## Critical Rule
Never trust IDs supplied by clients. Every resource access must be authorized server-side.

## Admin Security
- Strong authentication
- Least privilege
- Separate admin interface
- Audit all privileged changes
- Optional MFA for privileged users

## Incident Response
Detect → Contain → Investigate → Remediate → Recover → Post-incident review.
