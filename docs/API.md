# API contract — development increment 0.2.0

Base `/api/v1`. JSON. Successful authenticated calls use `Authorization: Bearer <accessToken>`; roles and ownership derive from server-side identity. Errors contain `code`, `message`, `traceId` (error occurrence ID; full correlation tracing pending), `fieldErrors`.

| Method | Path | Authorization | Response |
|---|---|---|---|
| POST | /auth/register | public | 201 user |
| POST | /auth/login | public | accessToken, refreshToken, expiresIn (seconds), user |
| POST | /auth/refresh | public, valid refresh token | rotated token pair |
| POST | /auth/logout | bearer | 204 session revoked |
| GET | /users/me | bearer | current user |
| PUT | /users/me | bearer | updated display name; email and roles unchanged |
| GET | /users/me/addresses | bearer | own saved addresses |
| POST | /users/me/addresses | bearer | 201 saved address |
| PUT | /users/me/addresses/{id} | owner | updated address |
| PUT | /users/me/addresses/{id}/default | owner | make address default |
| DELETE | /users/me/addresses/{id} | owner | 204 removed; default reassigned if necessary |
| GET | /cities | public | city list |
| GET | /businesses | public | published businesses, filters q/category/cityId/page/size |
| GET | /businesses/{id} | public | approved business only |
| POST | /businesses | bearer | 201 pending business |
| GET | /businesses/mine | bearer | owned businesses including status |
| PUT | /businesses/{id} | owner | revised pending submission (unapproved only) |
| PUT | /businesses/{id}/profile | approved owner | update public description, contact number and hours; audit event |
| GET | /admin/businesses/pending | admin | paginated pending queue |
| POST | /admin/businesses/{id}/verification | admin | reviewed business; audit event |
| GET | /businesses/{id}/products | public | published products of approved business |
| GET | /businesses/{id}/products/mine | approved owner | all own products |
| POST | /businesses/{id}/products | approved owner | 201 product |
| PUT | /products/{id} | approved owner | updated product |
| DELETE | /products/{id} | approved owner | 204 unpublished |
| GET | /search | public | businesses + products; filters q/type/cityId/category/page/size |

Admin verification endpoint is placed under `/admin` for explicit security boundary, rather than `/businesses/{id}/verification` listed in v1.0. Request fields are `decision` (`APPROVED`, `REJECTED`, `CHANGES_REQUESTED`) and `note` (required for non-approval). A reviewer cannot approve their own submitted business.

Business submission example (use valid city ID from GET /cities):
```json
{"name":"Example shop","category":"Groceries","cityId":"10000000-0000-4000-8000-000000000001","area":"Example area","address":"Example public address","description":"Development fixture"}
```
Product create/update:
```json
{"name":"Example item","category":"Groceries","description":"Development fixture","price":50.00,"inStock":true,"published":false}
```
Registration requires `email`, `displayName`, `password`; login requires email/password; refresh requires `refreshToken`. Duplicate registration is rejected with 409. Access denied 401/403. Public requests for non-approved businesses return 404. Search result is `{ "businesses": [...], "products": [...] }` and accepts type `all`, `business`, `product`. Page starts at zero, size 1–100, default 20 per result type. The service search type is planned but not implemented.

## v0.2.0 profile, address and inventory contracts

Update current display name: `PUT /users/me` with `{ "displayName": "Example Customer" }`. Updating email, password or roles is not part of this endpoint.

Address create/update request (India-only PIN and mobile format for initial Degloor launch):
```json
{"label":"Home","recipientName":"Example Customer","phone":"9000000000","line1":"Example house and street","line2":"Optional landmark","area":"Example area","cityId":"10000000-0000-4000-8000-000000000001","postalCode":"431717","isDefault":true}
```
The first address is automatically default. Selecting another default is atomic within the user's address book. The default cannot be unset directly; choose another address instead. Removing the default selects the oldest remaining address; removing the final address leaves the book empty. Unknown or other-user IDs return 404 without confirming existence. Addresses are never public, even to an unrelated business owner.

Approved business profile update (`PUT /businesses/{id}/profile`):
```json
{"publicPhone":"9000000000","openingHours":"Mon–Sat, 10 AM–8 PM","description":"Example public description"}
```
This request replaces those three public fields only. Contact number and hours may be blank; the approved name, category, location and address are unchanged. Businesses should publish a contact number they authorize for public display. Hours are descriptive text, not a live open/closed guarantee.

Product create/update accepts optional `sku` (case-insensitive unique per business), `variantLabel` (single label such as 500 g), and `stockQuantity` (integer 0–1,000,000, or null for manual in/out availability). When quantity is supplied, positive quantity means in stock and zero means out of stock, regardless of `inStock`. When omitted or null, manual `inStock` applies and quantity is cleared. Uniqueness conflict returns 409. Public search and catalogue endpoints return `sku` and `stockQuantity` as null to avoid disclosing inventory details. Product images, multi-variant relations and transactional stock reservation are future work.
