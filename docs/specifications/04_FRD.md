# Functional Requirements Document (FRD)
## DEGLOOR ONE v1.0

### Authentication
**FR-001** System shall authenticate registered users.  
**FR-002** System shall enforce role-based authorization.  
**FR-003** System shall reject expired/invalid credentials.

### Business
**FR-010** Business owners shall submit onboarding information.  
**FR-011** Admins shall approve, reject or request changes.  
**FR-012** Approved businesses shall become discoverable.

### Catalogue
**FR-020** Business users shall create/update/delete products.  
**FR-021** Customers shall view published products only.  
**FR-022** Stock availability shall be represented.

### Search
**FR-030** Search shall return relevant published businesses/products/services.  
**FR-031** Search shall support category and location filters.

### Orders
**FR-040** Customer shall create cart.  
**FR-041** System shall validate cart before checkout.  
**FR-042** System shall create order atomically.  
**FR-043** Customer shall view order status.  
**FR-044** Business shall update permitted order states.

### Payments
**FR-050** System shall create payment intent/order.  
**FR-051** System shall process provider callbacks/webhooks securely.  
**FR-052** System shall record immutable transaction references.

### Delivery
**FR-060** System shall create delivery assignment.  
**FR-061** Partner shall accept/reject where applicable.  
**FR-062** Partner shall update pickup and delivery states.  
**FR-063** Customer shall see delivery status.

### Reviews
**FR-070** Eligible customers shall submit ratings.  
**FR-071** Admin shall moderate reported reviews.

### Notifications
**FR-080** System shall send event notifications.  
**FR-081** Notification delivery status shall be recorded where supported.

### Administration
**FR-090** Admin shall manage platform entities.  
**FR-091** Sensitive admin actions shall be audited.
