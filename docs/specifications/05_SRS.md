# Software Requirements Specification (SRS)
## DEGLOOR ONE v1.0

## Scope
This SRS translates product requirements into software behavior for the MVP.

## System Context
Flutter mobile apps and React web portals communicate with a versioned Spring Boot REST API. PostgreSQL stores transactional data.

## Core Components
- Identity/Auth
- User/Profile
- Business
- Catalogue
- Search
- Cart
- Order
- Payment
- Delivery
- Service
- Review
- Notification
- Admin
- Audit

## Data Integrity
Order, payment and inventory transitions must be transactionally safe. External payment state must be reconciled through verified callbacks/webhooks.

## Error Handling
APIs shall return consistent error envelopes containing code, message, trace/correlation ID and field errors when applicable.

## API Versioning
All public APIs use `/api/v1/...` during MVP.

## Configuration
Secrets must be externalized and never committed to source control.

## Logging
Logs must avoid payment secrets, passwords, authentication tokens and unnecessary personal data.
