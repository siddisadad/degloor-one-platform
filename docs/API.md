# API contract — development increment 0.8.0

Base `/api/v1`. JSON. Successful authenticated calls use `Authorization: Bearer <accessToken>`; roles and ownership derive from server-side identity. Errors contain `code`, `message`, `traceId` (error occurrence ID; full correlation tracing pending), `fieldErrors`.

Interactive API reference: run the backend locally and open `/swagger-ui.html`; the machine-readable OpenAPI document is at `/v3/api-docs`. Use the access token from `/auth/login` with Swagger UI's **Authorize** dialog for protected endpoints. Documentation endpoints are disabled in the production profile.

### Swagger module documents (development or trusted staging)

| Group | OpenAPI JSON |
|---|---|
| Authentication and account | `/v3/api-docs/01-account` |
| Businesses and product catalogue | `/v3/api-docs/02-directory` |
| Orders, payments and delivery | `/v3/api-docs/03-commerce` |
| Services and reviews | `/v3/api-docs/04-services` |
| Employment and jobs | `/v3/api-docs/05-jobs` |
| Offers and business growth | `/v3/api-docs/06-growth` |
| Notifications, support and notice | `/v3/api-docs/07-support` |
| Administration | `/v3/api-docs/08-admin` |

The full specification is available at `/v3/api-docs` (JSON) and `/v3/api-docs.yaml` (YAML). Each API operation indicates whether opaque bearer authentication is required. Administrator routes also describe the applicable roles; endpoint-specific role and ownership checks still apply. The documentation uses a relative server URL; Swagger does not persist access tokens or accept query-string configuration overrides. The references describe cash checkout and the disabled-by-default local UPI simulator, not a real payment gateway.

Test the documentation using `python3 scripts/swagger_smoke.py` on the local development instance. The CI smoke suite checks group coverage, bearer requirements, the UI/JSON/YAML resources and unauthenticated rejection. Production configuration refuses attempts to enable Swagger, and the edge returns 404 for all documentation paths.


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
| GET | /businesses/community | public | public-source directory listings, filters cityId/q/category/page/size; entries are not owner-verified |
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
| GET | /search | public | businesses + products + services + jobs; filters q/type/cityId/category/page/size |

Admin verification endpoint is placed under `/admin` for explicit security boundary, rather than `/businesses/{id}/verification` listed in v1.0. Request fields are `decision` (`APPROVED`, `REJECTED`, `CHANGES_REQUESTED`) and `note` (required for non-approval). A reviewer cannot approve their own submitted business.

Business submission example (use valid city ID from GET /cities):
```json
{"name":"Example shop","category":"Groceries","cityId":"10000000-0000-4000-8000-000000000001","area":"Example area","address":"Example public address","description":"Development fixture"}
```
Product create/update:
```json
{"name":"Example item","category":"Groceries","description":"Development fixture","price":50.00,"inStock":true,"published":false}
```
Registration requires `email`, `displayName`, `password`; login requires email/password; refresh requires `refreshToken`. Duplicate registration is rejected with 409. Access denied 401/403. Public requests for non-approved businesses return 404. Search result is `{ "businesses": [...], "products": [...], "services": [...], "jobs": [...] }` and accepts type `all`, `business`, `product`, `service`, `job`. Page starts at zero, size 1–100, default 20 per result type. Unselected result types return empty lists.

Development preview data: public business, provider and job records may include `isDemo: true`. These are clearly marked sample listings, are not verified real entities, and must not accept orders, service requests or job applications. The V10 migration seeds one of each for local UI preview by default; their backing accounts are disabled. Set `APP_DEMO_DATA_ENABLED=false` to skip local seed rows. The production profile always disables these inserts.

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
{"items":[{"id":"<cart item UUID>","productId":"<product UUID>","businessId":"<business UUID>","businessName":"Example shop","name":"Example item","variantLabel":"500 g","unitPrice":50.00,"quantity":2,"available":true}],"subtotal":100.00,"quote":"<64-character server quote>","checkoutReady":true,"appliedOffer":null,"discountAmount":0.00,"netSubtotal":100.00}
```
Unavailable products can be removed. Adding another business or invalid stock returns 409. The server computes the quote and prices; client amounts are not trusted. On conflict fetch cart again, review current total and submit a new checkout.

Checkout body:
```json
{"idempotencyKey":"<new UUID for this checkout attempt>","fulfillment":"DELIVERY","addressId":"<own saved address UUID>","quote":"<quote from GET /cart>"}
```
For pickup send `"fulfillment":"PICKUP","addressId":null`. Delivery address must belong to the customer and match the business city; PIN is format-validated but no geocoding/zone check is implemented. Cash method is derived from fulfillment. A reused key with different checkout fields returns 409; same key and fields returns the existing order (possibly with a later status), even if cart is empty. Use the same UUID when retrying an uncertain request; do not send a new key until intentionally starting a different checkout.

Summaries contain `id,businessId,businessName,customerName,fulfillment,status,subtotal,paymentMethod,paymentStatus,createdAt`. Detail is `{summary,deliveryAddress,items,history}`. Delivery address is the order snapshot, null for pickup; item snapshots contain `productId,name,variantLabel,unitPrice,quantity`, history entries contain `status,at`. List endpoints accept page (zero based) and size (1–100). Other-customer order IDs and wrong-business order IDs return 404; a non-owner business order request returns 403. Payment status is separate from order status; V3 used the merchandise subtotal as the cash amount due; V4 adds delivery fee and V7 adds basket discount. See the current checkout contract below.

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

Checkout adds optional `deliveryMode` (`PICKUP`, `BUSINESS_DELIVERY`, `PLATFORM_DELIVERY`), `paymentMethod` (`CASH`, `UPI_SANDBOX`) and `expectedDeliveryFee` (decimal ₹). Existing requests retain cash and pickup/business delivery with zero separate fee; same request/idempotency key from V3 keeps replay compatibility. For platform delivery use fulfillment DELIVERY, an owned same-city delivery address with an active configured PIN, and the current fee from `GET /delivery/options?addressId=...`. Stale fee or unavailable zone returns 409, missing platform fee 400. V4 calculated total = merchandise subtotal + delivery fee; V7 subtracts any applied basket discount. Order summary now includes deliveryMode, deliveryFee, total, deliveryId and deliveryStatus (null for non-platform orders). No taxes or additional charges.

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

## v0.5.0 services, reviews, notifications and complaints

### Service provider discovery and verification

| Method | Path | Authorization | Response |
|---|---|---|---|
| GET | /services/categories | public | active categories |
| GET | /services/providers | public | approved providers, optional q, cityId, categoryId, availableOnly, minRating (0–5), page/size |
| GET | /services/providers/{id} | public | approved provider with active category/active account |
| GET | /services/me | bearer | own private profile or 404 |
| PUT | /services/me | bearer, unapproved | profile submission/re-submission |
| PUT | /services/me/availability | approved provider | available boolean |
| GET | /admin/service-categories | admin | all categories |
| POST | /admin/service-categories | admin | 201 category; name, description, active |
| PUT | /admin/service-categories/{id} | admin | update category |
| GET | /admin/service-providers | admin | paginated profiles; optional status |
| POST | /admin/service-providers/{id}/verification | admin | decision APPROVED/REJECTED, note required on rejection |

Profile request: `{"name":"Example service","cityId":"<city UUID>","area":"Example area","phone":"9000000000","description":"Example public description","categoryIds":["<active category UUID>"]}`. Select one to eight unique active categories. Verified identity cannot be overwritten by provider; use availability to accept new requests. Public responses include id/name/cityId/cityName/area/description/available/categories/averageRating/reviewCount, not user ID, phone or review note. Average of no ratings is 0 with count 0. /search supports type service; all now returns `services` as well as existing businesses/products.

| Method | Path | Authorization | Response |
|---|---|---|---|
| POST | /service-requests | bearer customer | 201 scheduled request detail |
| GET | /service-requests | bearer | own customer request summaries |
| GET | /services/me/requests | approved provider | own incoming request summaries |
| GET | /service-requests/{id} | customer or corresponding approved provider | scoped detail/history |
| POST | /service-requests/{id}/status | customer or corresponding approved provider | updated request detail |
| GET | /admin/service-requests | admin | paginated summaries; optional status, no full address |

Booking body:

```json
{"idempotencyKey":"<UUID>","providerId":"<provider UUID>","categoryId":"<category UUID>","addressId":"<own saved address UUID>","details":"Synthetic description","scheduledStart":"<ISO 8601 timestamp with offset>","durationMinutes":60}
```

Start must be between 5 minutes and 90 days in future; duration 30–240 minutes; user must own same-city address; category must be active for an approved, available provider; self-booking rejected. Same key/same normalized request returns existing 201; conflicting key 409. Provider schedule checked at acceptance, overlapping accepted appointments 409. Summary contains ID, provider ID/name, category and customer names, area, scheduled start/end, status and createdAt. Detail is `{summary,details,address,history}`. Customer sees immutable order/request address; provider sees full address only during ACCEPTED/IN_PROGRESS/AWAITING_CONFIRMATION, not before acceptance or terminal states. Admin overview contains no exact address. Send `{"status":"ACCEPTED"}` for transition:

| Actor | Current | Next |
|---|---|---|
| Provider | REQUESTED | ACCEPTED or DECLINED |
| Customer | REQUESTED | CANCELLED |
| Provider | ACCEPTED | IN_PROGRESS or CANCELLED |
| Customer | ACCEPTED | CANCELLED |
| Provider | IN_PROGRESS | AWAITING_CONFIRMATION |
| Customer | AWAITING_CONFIRMATION | COMPLETED |

Same valid status retry is safe; invalid actor/transition 409, unrelated IDs 404. Terminal requests are immutable. No financial amount, service payment or automatic calendar expiry.

### Reviews & moderation

| Method | Path | Authorization | Response |
|---|---|---|---|
| POST | /reviews | completed transaction's customer | 201 own review |
| GET | /reviews/mine?orderId={id} or ?serviceRequestId={id} | customer owner | own review or 404 |
| GET | /businesses/{id}/reviews | public | averageRating, reviewCount, paginated items |
| GET | /services/providers/{id}/reviews | public | averageRating, reviewCount, paginated items |
| POST | /reviews/{id}/reports | authenticated other user | 201 report |
| GET | /admin/reviews/reported | admin | queue of reviews with unresolved reports |
| GET | /admin/reviews/{id} | admin | review, private report reasons and moderation history |
| POST | /admin/reviews/{id}/moderate | admin | KEEP/HIDE, required note, resolved report queue |

Review creation `{"orderId":"<completed order UUID>","rating":5,"comment":"Example review"}` or use serviceRequestId instead (not both). The server derives business/provider from completed transaction. No self-review; one review per completed source. Identical repeat safe, changed duplicate 409. Public items contain id/rating/comment/createdAt only. Report body `{"reason":"Example reason"}`. Admin moderation `{"decision":"HIDE","note":"Policy decision"}`; HIDE excludes review from aggregate/list. KEEP resolves reports without hiding. No edit/appeal/automatic moderation. Do not include personal details in public comments.

### In-app notifications and preferences

| Method | Path | Authorization | Response |
|---|---|---|---|
| GET | /notifications | bearer | own items and unreadCount; unread boolean, page/size |
| PUT | /notifications/{id}/read | owner | item with readAt, repeat safe |
| PUT | /notifications/read-all | bearer | 204 mark all own messages read |
| GET | /notifications/preferences | bearer | inAppEnabled |
| PUT | /notifications/preferences | bearer | set inAppEnabled boolean |

Transactional event key is deduplicated per recipient. Existing order, payment, delivery, verification, service, review and complaint flows produce generic in-app messages. Disabled preference suppresses future insertions; previous messages remain. No outbound channel. Other-user message IDs 404.

### Complaints and monitoring

| Method | Path | Authorization | Response |
|---|---|---|---|
| POST | /complaints | bearer, linked transaction party | 201 own ticket |
| GET | /complaints | bearer | own paginated summaries |
| GET | /complaints/{id} | reporter | ticket and history |
| GET | /admin/complaints | admin | paginated queue, optional status |
| GET | /admin/complaints/{id} | admin | ticket detail |
| POST | /admin/complaints/{id}/status | admin, not reporter | response/status history |
| GET | /admin/community/summary | admin | counts of verification/category/request/review/ticket state |

Ticket body `{"idempotencyKey":"<UUID>","subject":"Example issue","description":"Synthetic ticket","serviceRequestId":"<own service UUID>"}`. orderId may replace serviceRequestId; omit both for general support. Never supply both. Linked transaction party is customer or corresponding business/service provider. Ticket remains private to reporter/admin, not counterparty. Same key exact retry safe; different data 409. Admin body `{"status":"IN_REVIEW","response":"We are reviewing the issue"}`, then RESOLVED with response. OPEN may also resolve directly; same state/response repeat safe; resolved terminal. Reporter sees admin response, not internal actor ID. No attachments/chat/appeal or automatic refund. All list endpoints page 0+, size 1–100 unless otherwise specified.

## v0.6.0 employment

### Public vacancies and private profiles

| Method | Path | Authorization | Response |
|---|---|---|---|
| GET | /jobs | public | paginated open vacancies |
| GET | /jobs/{id} | public | approved, open vacancy or 404 |
| GET | /job-seeker/me | bearer | own private profile or 404 |
| PUT | /job-seeker/me | bearer | saved profile, grants JOB_SEEKER |
| GET | /employer/me | bearer | own employer profile or 404 |
| PUT | /employer/me | bearer | pending employer submission |
| GET | /admin/employers | admin | paginated employer queue, optional status |
| POST | /admin/employers/{id}/verification | admin, not employer | verification status and review note |

Public job filters: q (max 150), cityId, category (case-insensitive exact match), employmentType (FULL_TIME, PART_TIME, CONTRACT, INTERNSHIP), page and size. Search type job and all include open job listings. Public DTO includes job UUID, employer display name, city/name, title/category/area, description/requirements, employment type, vacancies/remainingVacancies, salaryMin/salaryMax, applyBy and publishedAt. No private contact, candidate data or employer user ID.

Seeker body: `{"name":"Example candidate","cityId":"<UUID>","phone":"9000000000","skills":"Example skills","education":"Example education","experienceYears":2,"summary":"Optional summary","alertsEnabled":true,"alertCategory":"Retail"}`. Name/phone/skills/education/city required, experience 0–60. Optional alertCategory blank matches all categories in selected city. Alerts default off in UI; global inAppEnabled preference also applies. Employer body: `{"name":"Example employer","cityId":"<UUID>","area":"Example area","phone":"9000000001","description":"Example employer description"}`. Verification body: `{"decision":"APPROVED","note":"Optional note"}` or REJECTED with required note. Pending/rejected profile can be resubmitted; approved identity changes require administrative review. Approval grants EMPLOYER.

### Employer vacancies and moderation

| Method | Path | Authorization | Response |
|---|---|---|---|
| GET | /employer/jobs | approved employer | own paginated vacancies |
| POST | /employer/jobs | approved employer | 201 vacancy draft |
| PUT | /employer/jobs/{id} | approved owner | saved draft |
| POST | /employer/jobs/{id}/submit | approved owner | pending moderation |
| POST | /employer/jobs/{id}/close | approved owner | closed vacancy |
| GET | /admin/jobs | admin | paginated queue, optional status |
| POST | /admin/jobs/{id}/moderation | admin, not owner | moderated vacancy |
| GET | /admin/employment/summary | admin | pending/approved employers, pending/published-status jobs, application/hire counts |

Vacancy body: `{"title":"Example position","category":"Retail","area":"Example area","description":"Example duties","requirements":"Example requirements","employmentType":"FULL_TIME","vacancies":2,"salaryMin":10000,"salaryMax":15000,"applyBy":"YYYY-MM-DD"}`. Deadline must be today through 180 days ahead in Asia/Kolkata. Vacancies 1–100. Salary bounds monthly INR, both omitted/null or both nonnegative ascending with at most two decimal places. No inferred salary. Job status DRAFT → PENDING → PUBLISHED or REJECTED; rejected may be edited to draft and resubmitted; owner may close draft/pending/rejected/published jobs. Admin body `{"decision":"PUBLISH","note":"Optional note"}`, REJECT or REMOVE (note required). REMOVE only for published job. Closed and removed are terminal. Published status does not imply a currently open listing: expired, filled, unapproved/inactive-employer jobs are excluded. Managed DTO contains job, status, reviewNote, applicationCount; admin summary publishedJobs counts persisted PUBLISHED status.

### Applications

| Method | Path | Authorization | Response |
|---|---|---|---|
| POST | /jobs/{id}/applications | bearer with seeker profile, not employer owner | 201 application |
| GET | /job-applications | bearer | own applications |
| GET | /job-applications/{id} | candidate or corresponding employer | application + history |
| GET | /employer/jobs/{id}/applications | approved job owner | paginated consented candidates |
| POST | /job-applications/{id}/status | application party | updated application |

Apply body `{"coverNote":"Optional, up to 1000 characters","consent":true}`. Explicit true required. Unique (job, seeker); same normalized cover note returns same application, differing retry returns 409; no repeat application even after withdrawal. Eligibility: job published, approved active employer, deadline inclusive, unfilled position, private profile exists, not own employer. Candidate snapshot contains name, phone, cityName, skills, education, experienceYears and summary; profile edits never change previous applications. Application DTO includes id/jobId/jobTitle/employerName/jobStatus/status/candidate/coverNote/createdAt/history. Only respective candidate and employer can read it; administrators see aggregate counts, not candidate records. Withdrawn employer view has null candidate and coverNote; candidate retains snapshot. Prior disclosure cannot be revoked.

Status body `{"status":"SHORTLISTED"}`. Employer APPLIED → SHORTLISTED → INTERVIEW or HIRED; INTERVIEW → HIRED; any active application may be rejected. Candidate may WITHDRAWN from any active state. HIRED/REJECTED/WITHDRAWN terminal; same-state retry does not add history. Vacancy row is locked before application row; existing applications can continue on closed/expired jobs, but removed jobs freeze recruitment except rejection or withdrawal. HIRED cannot exceed vacancy limit. Application history and notification are transactional; no job contact or candidate info in inbox text. Approval alerts are opt-in, city/category matched, globally preference-aware and duplicate-safe. All list endpoints default page 0 and size 20, max 100.

## v0.7.0 business growth

### Offers and checkout

| Method | Path | Authorization | Response |
|---|---|---|---|
| GET | /offers | public | current eligible-business live offers, optional cityId/businessId/page/size |
| GET | /businesses/{id}/offers/mine | approved owner | own paginated campaigns including scheduled, paused, expired, removed |
| POST | /businesses/{id}/offers | approved owner | 201 scheduled offer |
| PUT | /businesses/{business}/offers/{id}/status | approved owner | ACTIVE or PAUSED |
| GET | /admin/offers | admin | paginated campaign queue, optional status |
| POST | /admin/offers/{id}/remove | admin | terminal REMOVED with required audit note |

Offer body: `{"title":"Example basket offer","description":"Optional public description","discountType":"PERCENT","discountValue":10,"minimumSubtotal":100,"startsAt":"2026-12-25T10:00:00+05:30","endsAt":"2026-12-30T18:00:00+05:30"}` (dates are examples; choose valid current/future times). Type PERCENT is positive and at most 90%; FIXED INR value positive and strictly less than minimum subtotal. Minimum nonnegative, values max two fractional digits. Start within past 1 day to next 180 days, end in future, duration at most 90 days. Approved owner may create up to 50 unexpired nonremoved offers; terms immutable; pause/create replacement rather than edit. Owner status body `{"status":"PAUSED"}`; expired offers cannot resume; admin removal body `{"note":"Moderation reason"}`. Public list has active, currently scheduled offers of approved/active businesses; minimum basket eligibility is checked only on cart. No codes, stacking, redemption quotas or hidden price changes.

Current cart fields: existing items/subtotal/quote/checkoutReady plus appliedOffer (null, or `{"id":"<offer UUID>","title":"Example basket offer","discount":10.00}`), discountAmount and netSubtotal. Subtotal remains gross merchandise. Single largest eligible monetary discount selected, ties deterministic by UUID; rounded half-up to two decimals, positive basket retains at least INR 0.01. Zero-priced/zero-effective-discount basket gets no offer. Server quote includes selected offer+discount (unchanged legacy quote if no offer). V7 checkout locks business row shared after inventory locks; offer mutation locks business row exclusively. Exact idempotent checkout replay returns stored order even after campaign removal. Changed best discount/offer yields 409 requiring fresh cart and customer confirmation.

Order summaries add offerId, offerTitle and discountAmount. Order item prices remain gross snapshots. Total and payment.amount are `subtotal - discountAmount + deliveryFee`; delivery fee never discounted. Offer snapshots are immutable and a cancellation does not change historical discount or fee amounts. V7 replaces the derived total expression; existing V1–V6 orders retain their amounts because discount defaults to zero. No refunds or real gateway added.

### Featured placement and plan metadata

| Method | Path | Authorization | Response |
|---|---|---|---|
| GET | /featured | public | current placements, optional cityId/page/size |
| GET | /admin/featured | admin | all paginated placements |
| POST | /admin/featured | admin | schedule/upsert business or product target |
| PUT | /admin/featured/{id}/status | admin | active flag update |
| GET | /subscription-plans | public | active plan metadata |
| GET | /admin/subscription-plans | admin | all plan metadata |
| PUT | /admin/subscription-plans/{code} | admin | upsert plan metadata |
| GET | /businesses/{id}/subscription | approved owner | effective plan and assignment snapshot |
| GET | /admin/businesses/{id}/subscription | admin | same for approved business |
| PUT | /admin/businesses/{id}/subscription | admin | replace manual assignment |
| GET | /admin/growth/businesses | admin | paginated approved business references, optional q |

Feature body `{"businessId":"<approved business UUID>","productId":"<published owned product UUID>","startsAt":"<ISO offset datetime>","endsAt":"<ISO offset datetime>"}`; omit productId for the entire business. Same time window constraints as offers. Unique business/product target (including null), upsert extends/replaces schedule and activates; body `{"active":false}` pauses. Public result contains business and optional product names/price/stock, city, scheduled window and active flag; public visibility requires live schedule, approved active business and published matching product. Explicitly labelled placement, not paid placement or organic ranking change.

Plan code uppercase alphanumeric/underscore, max 30, starts with letter. Body `{"name":"Growth","description":"Proposed business tools","monthlyPrice":null,"active":true}`. Price optional reference INR/month; FREE remains active and zero-priced. Initial FREE/GROWTH/PRO, latter unpriced. Assignment body `{"planCode":"GROWTH","startsOn":"YYYY-MM-DD","endsOn":"YYYY-MM-DD"}`. Inclusive IST dates; today through 90 days ahead, duration at most 366 calendar days. Admin replaces current assignment (one per business) with name/price snapshot and audit entry; future/expired assignment falls back to FREE until effective, plan deactivation prevents new assignments but does not retroactively change snapshot. No payment, entitlements, SaaS invoice, cancellation charge or auto-renewal.

### Sales and customer engagement reporting

| Method | Path | Authorization | Response |
|---|---|---|---|
| GET | /businesses/{id}/analytics | approved owner | order cohort dashboard for own business |
| GET | /admin/growth/analytics | admin | platform cohort dashboard plus business performance |
| GET | /businesses/{id}/reports/daily.csv | approved owner | daily aggregate CSV |
| GET | /businesses/{id}/reports/products.csv | approved owner | top product snapshot CSV |
| GET | /businesses/{id}/reports/campaigns.csv | approved owner | top campaign CSV |
| GET | /admin/growth/reports/daily.csv | admin | platform daily CSV |
| GET | /admin/growth/reports/products.csv | admin | platform top product CSV |
| GET | /admin/growth/reports/campaigns.csv | admin | platform top campaign CSV |
| GET | /admin/growth/reports/businesses.csv | admin | top business CSV |

Optional `from=YYYY-MM-DD&to=YYYY-MM-DD` inclusive IST order creation dates. Both or neither; default past 30 calendar days including today; 1–90 days, no future end. Reports show **current** order/payment state of that creation cohort, not historical point-in-time state, settlement dates or accounting recognition. Consistent repeatable-read snapshot. Orders/cancelled/open include all cohort states. Sales aggregates count only COMPLETED with COLLECTED or SUCCESS payment. grossMerchandise=sum(subtotal), discounts=sum(discount_amount), netMerchandise=gross-discounts, deliveryFees separately, recordedCash and simulatedUpi=sum respective completed payment amounts including delivery fee; no representation of actual profit/revenue or bank settlement. distinctBuyers and repeatBuyers use completed paid orders (repeat means at least 2 in same cohort); averageNet uses completed paid count. Daily series includes zero days. Product rows grouped by product UUID and snapshot name/variant, gross **before** basket discount, quantity/count. Campaign rows show completed applied offers, discount and net merchandise. Admin business rows grouped by business UUID and snapshot name. Product/campaign/business tables and corresponding CSVs limited to top 100 by gross/net as applicable; daily CSV includes every selected date. Owner only sees own business; no customer IDs, names, phone/address or private candidate data; aggregate buyer counts only. CSV quotes strings, escapes quote characters and neutralizes formula-leading text; authenticated responses use no-store. Analytics no traffic/impression tracking, taxes, expenses, margins, actual payout or subscriber revenue.


## Version 0.8.0 administration and platform operations

All administration endpoints are under `/api/v1/admin` and require active ADMIN or SUPER_ADMIN bearer authentication. Paginated list endpoints default to page 0 / size 20; maximum size 100. Unauthorized 401, insufficient role 403, invalid input 400, missing resource 404, incompatible state or stale settings revision 409; rate-limited requests 429. No raw password/session hashes are returned.

| Method | Path | Authorization and behavior |
|---|---|---|
| GET | /platform/notice | public, only public service notice |
| GET | /admin/platform/summary | admin; operational counts and local health |
| GET | /admin/platform/users | admin; q, role, active, page, size |
| PUT | /admin/platform/users/{id}/access | admin; eligible nonprivileged account active/suspended |
| PUT | /admin/platform/users/{id}/admin-role | SUPER_ADMIN only; grant/revoke ADMIN |
| POST | /admin/platform/users/{id}/revoke-sessions | admin; revoke target sessions, protected target rules |
| GET | /admin/platform/businesses | admin; q, status, page, size |
| PUT | /admin/platform/businesses/{id}/access | admin; suspend/restore approved business |
| GET | /admin/platform/cases | admin; status, priority, assignedAdminId, overdue, page, size |
| PUT | /admin/platform/cases/{id} | admin; priority and optional assignment on unresolved case |
| GET | /admin/reviews | admin; all published/hidden reviews, status/page/size filters |
| POST | /admin/reviews/{id}/moderate | admin; KEEP/HIDE/RESTORE with note; see below |
| GET | /admin/platform/audit | admin; action, actorId, entityId, page, size |
| GET | /admin/platform/settings | admin; publicNotice, supportSlaHours, revision, updatedAt |
| PUT | /admin/platform/settings | admin; revision-checked setting change |
| POST | /admin/platform/sessions/cleanup | admin; expired refresh rows only, returns removed count |

**User access:** `{"access":"SUSPENDED","reason":"Policy reason"}` or ACTIVE. Suspension only for accounts without any business/provider/courier/employer profile and without active orders/bookings/applications; privileged accounts must first lose ADMIN, and SUPER_ADMIN targets are protected. `{"action":"GRANT","reason":"Delegated operator"}` or REVOKE for ADMIN only. Role change and access state change invalidate previous sessions. `{"reason":"Security reset"}` for explicit session revocation. Users cannot target themselves, ordinary ADMIN cannot manage privileged targets, SUPER_ADMIN cannot manage SUPER_ADMIN targets through API. Directory exposes administrative account id, email, display name, active, roles, refresh-valid session count and creation date. No role writes from generic registration. User access is not account deletion.

**Business access:** `{"status":"SUSPENDED","reason":"Verification review"}` or APPROVED. Only APPROVED↔SUSPENDED, no self-moderation. Suspension serialized with checkout and denied if nonterminal orders exist. Hidden from public discovery, catalogue, review, image, offer and featured APIs; existing transaction history preserved. Restoration requires active owner, not renewed KYC.

**Complaint triage:** `{"priority":"URGENT","assignedAdminId":"<active administrator UUID>","reason":"Escalation reason"}`. Null/omitted assignment clears it. LOW/NORMAL/HIGH/URGENT. Resolved cases cannot change triage; reporter may neither triage their own ticket nor be assigned to it. List sorted by priority then creation time; overdue means nonresolved created earlier than current SLA threshold. Resolution remains existing `POST /admin/complaints/{id}/status`; assignment does not grant exclusive access. User complaint detail is unchanged and excludes assignment/priority metadata.

**Review moderation:** `{"decision":"RESTORE","note":"Reviewed with policy"}`. HIDE can be proactive, RESTORE only hidden, KEEP only open reports. Review author and target owner cannot moderate their own review. Existing report history, exact retry behavior and public aggregate semantics retained.

**Settings:** `{"revision":0,"publicNotice":"Local service notice","supportSlaHours":48}`. Notice empty hides banner, max 300 characters. SLA 1–720 hours; revision mismatch 409. Response includes incremented revision only for actual change. Notice is plain text and is not HTML. Audit records settings change metadata, not notice body.

**Audit/health:** audit entries expose id, actorId, action, entityId, details, createdAt; no update/delete access. Results ordered newest first. New actions ACCOUNT_ACCESS, ADMIN_ROLE, SESSION_REVOKE, BUSINESS_ACCESS, COMPLAINT_TRIAGE, PLATFORM_SETTINGS, SESSION_CLEANUP; REVIEW_MODERATION records visibility outcome. Existing audit actions remain. Summary exposes total accounts, suspended, sessions valid/expired, business states, open orders/cases, overdue/unassigned cases, reported reviews, databaseStatus (successful query), uptimeSeconds and process-local rateLimitedRequests. Not a full observability stack. Expired-session cleanup uses refresh expiry only.

**Request limiting:** actual peer-IP + endpoint group; default 1,200 API/min and 60/min each login/register/refresh, configurable via deployment env. Rejected response HTTP 429 with JSON code RATE_LIMITED, Retry-After seconds, Cache-Control no-store; forwarded headers not trusted. Single process only; public health endpoint outside API bucket.


## v0.9.0 mobile integration

This increment adds a client, not new server endpoints. Mobile uses the API base configured through the `API_BASE` Dart define. Debug emulators may reach a loopback development API; release requires HTTPS. Public requests omit bearer credentials; protected requests use the in-memory access token, coalesce a refresh after 401, and retry once with the rotated token. A rejected refresh clears the session. The server validates authorization regardless of mobile navigation.

Checkout submits the current server quote and a stable idempotency key. The checkout request payment enum is `CASH` or `UPI_SANDBOX`; persisted order/delivery response methods are `CASH_ON_PICKUP`, `CASH_ON_DELIVERY` or `UPI_SANDBOX`. Cash completion requires explicit acknowledgement; platform delivery progression belongs to the assigned courier, not the seller. UPI simulation is test-only and server-configured. Service requests and complaints retain a stable request key for uncertain retries within the session.

Existing endpoint tables above remain authoritative. Advanced administration and employer operations continue through the web UI; private addresses and other protected details are rendered only if included by authorized server responses.

## v1.0.0 RC1 production operations
The compatible API now returns server-generated `X-Request-ID` on API responses; error `traceId` matches that request ID. API requests are marked no-store (public image caching follows the existing image response contract). In production, the verified direct edge overwrites a canonical client-IP header; untrusted forwarding headers cannot select client rate-limit buckets. Internal `GET /actuator/health/liveness` and `GET /actuator/health/readiness` expose status only; the edge exposes `GET /healthz` (readiness) and blocks actuator paths publicly. Actual online payment providers are not yet integrated. Production profile refuses sandbox mode; cash checkout remains available.
