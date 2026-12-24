# System Architecture Document
## DEGLOOR ONE v1.0

## Architecture Decision
Start with a **modular monolith**, not a microservice fleet.

```mermaid
flowchart TD
    A[Flutter Customer App] --> G[API Layer]
    B[Flutter Worker App] --> G
    C[React Business Portal] --> G
    D[React Admin Portal] --> G
    G --> S[Spring Boot Modular Backend]
    S --> DB[(PostgreSQL)]
    S --> Cache[(Redis - optional)]
    S --> Obj[Object Storage]
    S --> Pay[Payment Provider]
    S --> Push[Push Notification Provider]
```

## Backend Modules
auth, users, businesses, catalog, search, cart, orders, payments, delivery, services, jobs, reviews, notifications, offers, admin, audit.

## Evolution
Only extract services when scale, independent deployment, reliability or team ownership justify it.
