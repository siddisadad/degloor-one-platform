# API contract — development increment 0.4.0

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

## Profile, address and inventory contracts (v0.2.0 baseline)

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

Product create/update accepts optional `sku` (case-insensitive unique per business), `variantLabel` (single label such as 500 g), and `stockQuantity` (integer 0–1,000,000, or null for manual in/out availability). When quantity is supplied, positive quantity means in stock and zero means out of stock, regardless of `inStock`. When omitted or null, manual `inStock` applies and quantity is cleared. Uniqueness conflict returns 409. Public search and catalogue endpoints return `sku` and `stockQuantity` as null to avoid disclosing inventory details. The v0.3.0 extensions below add images, grouped labels and transactional stock reservation.

## v0.3.0 marketplace API (baseline; see v0.4 extensions below)

| Method | Path | Authorization | Response |
|---|---|---|---|
| GET | /products/{id}/image | public if published and approved | JPEG or PNG bytes, otherwise 404 |
| PUT | /products/{id}/image | approved owner | multipart file; 204 saved/replaced |
| DELETE | /products/{id}/image | approved owner | 204 removed |
| GET | /cart | bearer | own cart, current subtotal and quote |
| POST | /cart/items | bearer | 201 cart after add/merge |
| PUT | /cart/items/{id} | cart owner | 200 cart after replacing quantity |
| DELETE | /cart/items/{id} | cart owner | 204 removed |
| POST | /orders | bearer | 201 detail; same key + same request replays the original order |
| GET | /orders | customer | paginated own summaries |
| GET | /orders/{id} | customer owner | order detail |
| POST | /orders/{id}/cancel | customer owner | cancelled detail (PLACED only, repeat safe) |
| GET | /businesses/{id}/orders | approved business owner | paginated business order summaries |
| GET | /businesses/{business}/orders/{id} | approved business owner | order detail |
| POST | /businesses/{business}/orders/{id}/status | approved business owner | updated order detail |

Product create/update accepts optional `variantGroup` (max 100 characters). A nonblank group requires a nonblank `variantLabel`; the label is unique case-insensitively within that business and group. Product responses include `variantGroup` and `hasImage`. Existing product PUT semantics replace all supplied catalogue fields, including stock and group; omission clears optional fields. Existing reservation constraints prevent changing tracked stock to manual mode until outstanding reserved orders are terminal.

To upload a photo, send `multipart/form-data` with part named `file`, e.g. from a web file picker. Actual format must be JPEG or PNG. Max 2 MiB input/output, max 4096 px per dimension and 12 million pixels. The server decodes and re-encodes the image; wrong formats return 400, oversized multipart requests 413. A published image can be fetched without auth; draft images are not public.

Cart add uses `{"productId":"<product UUID>","quantity":1}` (1–99). Adding the same product increments its quantity; PUT uses `{"quantity":2}` to replace it. DELETE removes the cart item, not the product. A cart contains one business and at most 50 distinct products. Response:
```json
{"items":[{"id":"<cart item UUID>","productId":"<product UUID>","businessId":"<business UUID>","businessName":"Example shop","name":"Example item","variantLabel":"500 g","unitPrice":50.00,"quantity":2,"available":true}],"subtotal":100.00,"quote":"<64-character server quote>","checkoutReady":true}
```
Unavailable products can be removed. Adding another business or invalid stock returns 409. The server computes the quote and prices; client amounts are not trusted. On conflict fetch cart again, review current total and submit a new checkout.

Checkout body:
```json
{"idempotencyKey":"<new UUID for this checkout attempt>","fulfillment":"DELIVERY","addressId":"<own saved address UUID>","quote":"<quote from GET /cart>"}
```
For pickup send `"fulfillment":"PICKUP","addressId":null`. Delivery address must belong to the customer and match the business city; PIN is format-validated but no geocoding/zone check is implemented. Cash method is derived from fulfillment. A reused key with different checkout fields returns 409; same key and fields returns the existing order (possibly with a later status), even if cart is empty. Use the same UUID when retrying an uncertain request; do not send a new key until intentionally starting a different checkout.

Summaries contain `id,businessId,businessName,customerName,fulfillment,status,subtotal,paymentMethod,paymentStatus,createdAt`. Detail is `{summary,deliveryAddress,items,history}`. Delivery address is the order snapshot, null for pickup; item snapshots contain `productId,name,variantLabel,unitPrice,quantity`, history entries contain `status,at`. List endpoints accept page (zero based) and size (1–100). Other-customer order IDs and wrong-business order IDs return 404; a non-owner business order request returns 403. Payment status is separate from order status; merchandise subtotal is the cash amount due, no tax/fee calculation or online processing.

Business order status request: `{"status":"ACCEPTED","cashCollected":false}`. Permitted transitions:

| Current | Next |
|---|---|
| PLACED | ACCEPTED, CANCELLED |
| ACCEPTED | PREPARING, CANCELLED |
| PREPARING | READY, CANCELLED |
| READY | OUT_FOR_DELIVERY (delivery), COMPLETED (pickup), CANCELLED |
| OUT_FOR_DELIVERY | COMPLETED |
| COMPLETED, CANCELLED | terminal |

Completion requires `cashCollected:true` and records COLLECTED; all other actions require false. Cancellation records CANCELLED and restores reserved quantity. Invalid transition returns 409, missing collection confirmation returns 400. Repeating identical valid terminal or nonterminal status is safe. Customers may only request cancellation before acceptance. No actual funds transfer, refunds, assignment or courier tracking is performed.

## v0.4.0 payment and delivery extension

Checkout adds optional `deliveryMode` (`PICKUP`, `BUSINESS_DELIVERY`, `PLATFORM_DELIVERY`), `paymentMethod` (`CASH`, `UPI_SANDBOX`) and `expectedDeliveryFee` (decimal ₹). Existing requests retain cash and pickup/business delivery with zero separate fee; same request/idempotency key from V3 keeps replay compatibility. For platform delivery use fulfillment DELIVERY, an owned same-city delivery address with an active configured PIN, and the current fee from `GET /delivery/options?addressId=...`. Stale fee or unavailable zone returns 409, missing platform fee 400. Server calculates total = merchandise subtotal + delivery fee. Order summary now includes deliveryMode, deliveryFee, total, deliveryId and deliveryStatus (null for non-platform orders). No taxes or additional charges.

```json
{"idempotencyKey":"<UUID>","quote":"<server cart quote>","fulfillment":"DELIVERY","addressId":"<owned address UUID>","deliveryMode":"PLATFORM_DELIVERY","paymentMethod":"UPI_SANDBOX","expectedDeliveryFee":15.00}
```

### Payment API (local sandbox only)

| Method | Path | Authorization | Response |
|---|---|---|---|
| GET | /payments/options | bearer | sandboxEnabled |
| POST | /payments/create | customer owning order | create/reuse pending attempt |
| GET | /payments/orders/{orderId} | customer owning order | payment summary, attempts and transactions |
| POST | /payments/sandbox/{attemptId}/simulate | customer owning order, enabled local sandbox | simulate SUCCESS or FAILED |
| POST | /payments/webhook | HMAC signed sandbox callback | verified payment view |
| GET | /admin/payments | admin | paginated payment ledger, optional status |
| GET | /admin/payments/{orderId} | admin | payment and recorded attempt/events |

Create body `{"orderId":"<UUID>"}`; attempt has id, orderId, provider=LOCAL_SANDBOX, amountMinor (integer paise), currency=INR, status and createdAt. Simulation body `{"outcome":"SUCCESS"}` or FAILED. No real payment app is opened. A pending attempt is reused on repeated creates. Successful order cannot start another attempt; failed order can retry before acceptance. Pending UPI sandbox orders cannot be accepted by owner. Cancelling a paid sandbox order returns 409 until refund support exists.

The local webhook accepts JSON with `eventId,attemptId,providerReference,outcome,amountMinor,currency`. UUIDs identify event/attempt/provider reference; outcome SUCCESS or FAILED; currency INR. Header `X-Sandbox-Timestamp` is Unix seconds. Header `X-Sandbox-Signature` is lowercase hex HMAC-SHA256 of the literal timestamp string + '.' + **unmodified body bytes** using the local secret. Timestamps outside ±300 seconds and bad signatures return 401, body over 4096 bytes 413, unmatched amount/terminal or changed event conflict 409. Exact repeated event is idempotent; no duplicate immutable transaction. Disabled sandbox returns 503 on new UPI checkout, create/simulate/webhook. Secret stays in untracked environment, never frontend code.

Payment state PENDING → SUCCESS or FAILED → new PENDING attempt; unpaid cancellation CANCELLED. Cash state PENDING → COLLECTED or CANCELLED. Completed prepaid sandbox orders keep SUCCESS, not COLLECTED. Payment administration is read-only and does not represent bank settlement.

### Delivery API

| Method | Path | Authorization | Response |
|---|---|---|---|
| GET | /delivery/options?addressId={uuid} | owner of address | platformAvailable, platformFee, zoneName |
| GET | /admin/delivery-zones | admin | configured city/PIN zones |
| PUT | /admin/delivery-zones/{cityId}/{postalCode} | admin | upsert zone; name, fee, active |
| GET | /delivery-partners/me | bearer | own profile or 404 |
| PUT | /delivery-partners/me | bearer, unapproved profile | submit cityId, phone, vehicle |
| PUT | /delivery-partners/me/availability | approved partner | available boolean |
| GET | /admin/delivery-partners | admin | paginated profiles, optional status |
| POST | /admin/delivery-partners/{id}/verification | admin, not self | decision APPROVED/REJECTED, note on rejection |
| GET | /admin/deliveries | admin | paginated delivery summaries, optional status |
| POST | /admin/deliveries/{id}/assign | admin | partnerId; approved, available, eligible same-city partner |
| GET | /delivery-partners/me/assignments | approved partner | paginated assigned jobs |
| GET | /deliveries/{id} | customer, business owner, assigned partner or admin | detail, history; destination redacted for unaccepted/terminal courier and admin dispatch |
| POST | /deliveries/{id}/accept | assigned verified partner | accept boolean; false releases job to CREATED |
| POST | /deliveries/{id}/status | assigned verified partner | status PICKED_UP/IN_TRANSIT/DELIVERED; cashCollected boolean |

Admin zone fee is ₹0–₹1000, exact India PIN format, city must exist. Partner phone uses 10-digit Indian mobile format; vehicle is descriptive text. Out-of-city and inactive-zone platform checkout is rejected; zone changes do not alter existing order snapshots. Assignment requires order accepted/preparing/ready and paid if prepaid. Partner must be available and have no other active assignment. Partner does not see delivery address before acceptance or after terminal delivery; order customer and owner can still view their own snapshot. Courier progresses ACCEPTED → PICKED_UP (seller order must be READY) → IN_TRANSIT → DELIVERED. Cash completion requires explicit true; prepaid completion requires false. Owner cannot manually dispatch or complete a platform order. Customer cancellation before seller acceptance or owner cancellation through READY (unpaid/cash only) cancels delivery and restores reserved stock. Declined courier no longer has access. No GPS/OTP, actual courier network, refund, failed/returned delivery/reassignment after acceptance, or external payment integration.
