# API contract — implemented starter

Base `/api/v1`. JSON. Successful authenticated calls use `Authorization: Bearer <accessToken>`; roles and ownership derive from server-side identity. Errors contain `code`, `message`, `traceId` (error occurrence ID; full correlation tracing pending), `fieldErrors`.

| Method | Path | Authorization | Response |
|---|---|---|---|
| POST | /auth/register | public | 201 user |
| POST | /auth/login | public | accessToken, refreshToken, expiresIn (seconds), user |
| POST | /auth/refresh | public, valid refresh token | rotated token pair |
| POST | /auth/logout | bearer | 204 session revoked |
| GET | /users/me | bearer | current user |
| GET | /cities | public | city list |
| GET | /businesses | public | published businesses, filters q/category/cityId/page/size |
| GET | /businesses/{id} | public | approved business only |
| POST | /businesses | bearer | 201 pending business |
| GET | /businesses/mine | bearer | owned businesses including status |
| PUT | /businesses/{id} | owner | revised pending submission (unapproved only) |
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
