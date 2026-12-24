# Payment Architecture & Specification
## DEGLOOR ONE v1.0

## MVP
Support UPI and, where operationally appropriate, cash on delivery.

## Payment Flow
```mermaid
sequenceDiagram
    Customer->>API: Checkout
    API->>Payment Provider: Create payment
    Payment Provider-->>Customer: Payment UI
    Payment Provider-->>API: Verified webhook
    API->>DB: Record transaction
    API->>Order: Confirm payment state
    API-->>Customer: Updated order
```

## Rules
- Never store raw card credentials.
- Verify webhook signatures.
- Make webhook processing idempotent.
- Maintain payment and order state separately.
- Reconcile failed/pending transactions.
- Refunds must be auditable.

## Payment States
INITIATED, PENDING, SUCCESS, FAILED, REFUNDED, PARTIALLY_REFUNDED where supported.
