# Delivery Architecture & Specification
## DEGLOOR ONE v1.0

## Delivery Models
1. Business delivery
2. Platform delivery
3. Customer-to-customer
4. Business-to-business

## Delivery State Machine
CREATED → ASSIGNED → ACCEPTED → PICKED_UP → IN_TRANSIT → DELIVERED

Exceptions:
CANCELLED, FAILED, RETURNED.

## MVP Recommendation
Start with a limited delivery zone and a small partner pool. Allow business self-delivery/pickup to reduce operational risk.

## Partner Features
- Availability
- Assignment
- Accept/reject
- Navigation handoff
- Pickup confirmation
- Delivery confirmation
- OTP where needed
- Earnings

## Operational Metrics
Acceptance rate, pickup time, delivery time, failed deliveries, cancellations and partner utilization.
