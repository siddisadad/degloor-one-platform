# Acceptance Criteria
## DEGLOOR ONE v1.0

### US-001 Registration
- User can enter required information.
- Invalid input is rejected.
- Duplicate account is handled safely.
- Successful registration creates an active/pending account according to policy.

### US-004 Order
- Cart contains valid published products.
- Prices are revalidated at checkout.
- Delivery/pickup option is valid.
- Payment state is recorded.
- Order receives a unique ID.
- Customer can view status.

### US-020 Business Registration
- Required business information is validated.
- Submission creates pending verification status.
- Admin can approve/reject/request changes.
- Only approved businesses appear as verified/live.

### US-030 Worker Verification
- Required profile information is collected.
- Verification status is visible.
- Unverified workers cannot access restricted activities.

### General
Every acceptance test must cover success, validation failure, authorization failure and relevant retry/idempotency behavior.
