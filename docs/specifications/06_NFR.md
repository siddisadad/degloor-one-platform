# Non-Functional Requirements (NFR)
## DEGLOOR ONE v1.0

### Performance
**NFR-001** Normal API requests should target <500 ms under expected MVP load.  
**NFR-002** Search should target <1 second under normal conditions.  
**NFR-003** Mobile UI must remain responsive during network activity.

### Availability
**NFR-010** MVP production target: 99.5% monthly availability, excluding approved maintenance.

### Scalability
**NFR-020** Location, business and catalogue data must support multi-city expansion.

### Security
**NFR-030** HTTPS/TLS required in production.  
**NFR-031** Passwords must be strongly hashed.  
**NFR-032** RBAC required.  
**NFR-033** Rate limiting required on sensitive endpoints.  
**NFR-034** Audit logging required for privileged operations.

### Reliability
**NFR-040** Critical order/payment transitions must be idempotent where external retries are possible.

### Maintainability
**NFR-050** Backend modules must have clear boundaries.  
**NFR-051** Automated tests required for critical business logic.

### Accessibility
The UI should use readable typography, adequate touch targets, meaningful labels and accessible contrast.

### Localization
Architecture should support English, Marathi and Hindi without hard-coding user-visible strings.
