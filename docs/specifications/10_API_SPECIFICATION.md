# API Specification
## DEGLOOR ONE v1.0

## Base
`/api/v1`

## Authentication
- POST `/auth/register`
- POST `/auth/login`
- POST `/auth/refresh`
- POST `/auth/logout`

## Users
- GET `/users/me`
- PUT `/users/me`
- GET `/users/me/addresses`
- POST `/users/me/addresses`

## Businesses
- POST `/businesses`
- GET `/businesses/{id}`
- PUT `/businesses/{id}`
- GET `/businesses`
- POST `/businesses/{id}/verification`

## Catalogue
- GET `/businesses/{id}/products`
- POST `/businesses/{id}/products`
- PUT `/products/{id}`
- DELETE `/products/{id}`

## Search
- GET `/search?q=...&type=...&cityId=...`

## Cart
- GET `/cart`
- POST `/cart/items`
- PUT `/cart/items/{id}`
- DELETE `/cart/items/{id}`

## Orders
- POST `/orders`
- GET `/orders`
- GET `/orders/{id}`
- POST `/orders/{id}/cancel`

## Payments
- POST `/payments/create`
- POST `/payments/webhook`

## Delivery
- GET `/deliveries/{id}`
- POST `/deliveries/{id}/accept`
- POST `/deliveries/{id}/status`

## Services
- GET `/services/categories`
- GET `/services/providers`
- POST `/service-requests`

## Reviews
- POST `/reviews`
- GET `/businesses/{id}/reviews`

## Admin
All admin endpoints require privileged roles and audit logging.

## API Standards
JSON, consistent error envelope, idempotency keys for retriable financial/order operations, pagination, sorting and filtering.
