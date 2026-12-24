# Database Design Document
## DEGLOOR ONE v1.0

## Location Model
countries → states → districts → cities → areas

## Core Entities
users, roles, user_roles, addresses, businesses, business_documents, business_categories, business_hours, products, product_categories, product_images, inventory, carts, cart_items, orders, order_items, order_status_history, payments, payment_transactions, delivery_partners, delivery_assignments, delivery_status_history, service_providers, service_categories, service_requests, jobs, job_applications, reviews, notifications, offers, audit_logs.

## Key Rules
- Use UUID/strong non-sequential identifiers where appropriate.
- Add created_at/updated_at to mutable entities.
- Soft-delete only where business/legal requirements justify it.
- Never delete transactional history casually.
- Foreign keys required for integrity.
- Index high-volume search/filter columns.

## Example Relationships
User 1—N Address  
Business 1—N Product  
Cart 1—N CartItem  
Order 1—N OrderItem  
Order 1—N OrderStatusHistory  
Order 1—N PaymentTransaction  
DeliveryAssignment N—1 DeliveryPartner  
ServiceProvider N—N ServiceCategory
