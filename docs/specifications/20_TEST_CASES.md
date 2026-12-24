# Test Cases
## DEGLOOR ONE v1.0

| ID | Area | Test | Expected |
|---|---|---|---|
| TC-001 | Auth | Valid login | User authenticated |
| TC-002 | Auth | Invalid password | Access denied |
| TC-003 | Business | Submit registration | Pending verification |
| TC-004 | Business | Admin approves | Business becomes live |
| TC-005 | Catalogue | Add valid product | Product saved |
| TC-006 | Search | Search published product | Relevant result returned |
| TC-007 | Cart | Add product | Cart updated |
| TC-008 | Order | Checkout valid cart | Order created |
| TC-009 | Payment | Verified success webhook | Payment marked successful |
| TC-010 | Payment | Duplicate webhook | No duplicate transaction |
| TC-011 | Delivery | Assign partner | Assignment created |
| TC-012 | Delivery | Complete delivery | Order delivery completed |
| TC-013 | Service | Request provider | Service request created |
| TC-014 | Review | Review completed order | Review accepted |
| TC-015 | Security | Access another business product | Forbidden |
| TC-016 | Admin | Unauthorized admin access | Forbidden |
