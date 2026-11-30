# HTTP API reference (CAP-36)

This reference describes the implemented product, cart, order, admin-order, review and authentication endpoints. Examples use illustrative IDs and values; the JSON member names and status codes follow the controllers and DTOs. `GET` requests have no body; `204` responses have no body. Dates on orders are UTC ISO-8601 instants; review `createdAt` is a local date-time without a timezone. Page responses currently serialize Spring Data `Page` directly: examples show the essential fields; Spring also emits `pageable`, `sort`, `first`, `last`, `numberOfElements`, and `empty`. Spring Data warns that direct `PageImpl` serialization is not a stable long-term JSON contract.

## Authentication, CSRF and errors

- Session-backed browser authentication is `POST /login` (form fields `username` = email and `password`, with CSRF token). Success redirects to `/home`; failure redirects to `/login?error`. `POST /logout` requires CSRF and redirects to `/login?logout`.
- The separate `/api/auth/login` authenticates supplied credentials **for that request only** and returns a plain-text message; it does not save an authenticated session. `/api/auth/logout` returns a plain-text message and does not invalidate the browser session. Do not use these endpoints to establish/terminate a browser login. All `/api/auth/**` requests are CSRF-exempt.
- Public reads: product list/detail and product reviews. Cart, customer orders and review mutations require `CUSTOMER`; admin order and review endpoints require `ADMIN`. Other protected endpoints also follow the security configuration. A session cookie is required for protected requests; anonymous requests normally redirect `302` to `/login`. An authenticated user with the wrong role gets `403`.
- Mutations outside `/api/auth/**` require a valid Spring Security CSRF token, including cart, cancellation, reviews and admin status/moderation. HTML pages expose the token and header name in `_csrf` and `_csrf_header` meta tags; send the value using the named header (normally `X-CSRF-TOKEN`). Missing/invalid tokens return `403`, possibly before authentication or controller validation. Security-generated redirects and forbidden responses are **not guaranteed** to be `ProblemDetail` JSON.
- Controller-handled errors use `application/problem+json`: `{"type":"about:blank","title":"Validation failed","status":400,"detail":"One or more fields are invalid.","errors":{"comment":"Comment is required"}}`. Invalid JSON/enum: `400`, title `Invalid request`; bad pagination/ranges: `400`, title `Invalid request`; missing/inactive or foreign resources: `404`, title `Resource not found`; conflicts: `409`, title `Conflict`. `detail` depends on the failure. Unexpected server errors are `500`, title `Internal server error`. Login failures instead return `400` plain text (`Invalid email or password`).

### Authentication examples

| Request (body shown after `=>`) | Success response | Failure |
|---|---|---|
| `POST /api/auth/register` JSON `=> {"firstName":"Nora","lastName":"Test","email":"nora@example.com","password":"secret","phone":"99112233"}` | `201` JSON `User` (see below) | `400` validation, `409` duplicate email |
| `POST /api/auth/login` JSON `=> {"email":"nora@example.com","password":"secret"}` | `200` text `Authentication successful for: nora@example.com` | `400` text `Invalid email or password` |
| `POST /api/auth/logout` (no body) | `200` text `Logged out successfully` | — |
| `GET /api/auth/status` (no body) | `200` text `Authentication endpoint is operational` | — |
| `POST /login` form `=> username=nora%40example.com&password=secret&_csrf=<token>` | `302 Location: /home` and session cookie | `302 Location: /login?error` |
| `POST /logout` form `=> _csrf=<token>` (authenticated session) | `302 Location: /login?logout` | `403` without CSRF |

Registration requires nonblank first/last names (max 100 characters), valid nonblank email and nonblank password; `phone` is optional. Registration assigns `CUSTOMER` and responds with the `User` entity (not an auth token). Example serialized response (server-generated timestamps and ID vary):

```json
{"id":1,"firstName":"Nora","lastName":"Test","email":"nora@example.com","phone":"99112233","role":"CUSTOMER","enabled":true,"createdAt":"2026-11-27T10:00:00","updatedAt":"2026-11-27T10:00:00","addresses":[]}
```

`password` is write-only and is omitted from the JSON response.

## Products

| Request | Success response | Failure |
|---|---|---|
| `GET /api/products?page=0&size=10` | `200` paged `ProductResponse` (below) | `400` invalid page/size |
| `GET /api/products/1` | `200` `ProductResponse` (below) | `404` missing/inactive |

Both reads are public and return **active** products only. `page` defaults to `0`, must be nonnegative; `size` defaults to `10`, allowed 1–50. List order is `id ASC`. Sample list response:

```json
{"content":[{"id":1,"name":"Mouse","description":"Wireless","price":29.99,"stockQuantity":15,"active":true,"categoryId":2,"categoryName":"Electronics"}],"totalElements":1,"totalPages":1,"number":0,"size":10}
```

`GET /api/products/1` returns the same `content[0]` object without the page wrapper. With no active products (or a page past the end), the list returns `200` with `"content":[]`, `"totalElements":0` for an empty catalog (the latter may be nonzero for an out-of-range page).

## Customer cart

All examples require a CUSTOMER session. The server selects the customer's cart; path `itemId` identifies a **cart item**, not a product. Send `Content-Type: application/json` and CSRF for JSON mutations. All four successes below use the same `CartResponse` shape:

```json
{"cartId":1,"items":[{"id":2,"productId":10,"productName":"Mouse","quantity":2,"unitPrice":29.99,"available":true,"lineTotal":59.98}],"subtotal":59.98}
```

| Request (body after `=>`) | Success response example | Failure |
|---|---|---|
| `GET /api/cart` | `200` `CartResponse` above | `302` anonymous, `403` wrong role |
| `POST /api/cart/items` `=> {"productId":10,"quantity":2}` | `200` updated `CartResponse` above | `400` invalid fields, `404` product absent, `409` unavailable/stock |
| `PATCH /api/cart/items/2` `=> {"quantity":2}` | `200` updated `CartResponse` above | `400` nonpositive/missing quantity, `404` item absent/foreign, `409` inactive/stock |
| `DELETE /api/cart/items/2` (no body) | `200` `{"cartId":1,"items":[],"subtotal":0}` when last item removed | `404` item absent/foreign/already deleted |

`productId` and `quantity` must be positive integers. Adding the same product increases the existing item's quantity; adding/updating cannot exceed current stock. A cart does not reserve inventory. Unit prices are current prices; `available` indicates active product and enough current stock. Unavailable items remain in the cart and subtotal and can be deleted. If the customer has no cart, `GET` returns `{"cartId":null,"items":[],"subtotal":0}` without creating one. All mutations can also return `403` for missing/invalid CSRF or wrong role.

## Customer orders

There is **no JSON order-creation endpoint**: checkout is `POST /checkout` (HTML form with an owned `deliveryAddressId`, CSRF, and redirect to `/orders/{id}`). Customer order API reads and cancellation require a CUSTOMER session. List/default Spring `Pageable` is zero-based (`page=0`, `size=20`); the service sorts `createdAt DESC, id DESC` regardless of client sort. A nonpositive size or negative page is rejected; there is no enforced maximum size in this endpoint's service.

| Request | Success response example | Failure |
|---|---|---|
| `GET /api/orders?page=0&size=20` | `200` page containing `OrderResponse` below | `302` anonymous, `403` wrong role, invalid page/size rejected |
| `GET /api/orders/7` | `200` `OrderDetailResponse` below | `404` missing/foreign order |
| `POST /api/orders/7/cancel` (no body, CSRF) | `204` empty body | `404` missing/foreign, `409` ineligible/stock restoration failure, `403` CSRF/role |

Sample list (`GET /api/orders?page=0&size=20`):

```json
{"content":[{"id":7,"createdAt":"2026-11-27T10:00:00Z","status":"PENDING","total":59.98,"itemCount":1,"items":[{"productId":10,"productName":"Mouse","unitPrice":29.99,"quantity":2,"lineTotal":59.98}]}],"totalElements":1,"totalPages":1,"number":0,"size":20}
```

Sample detail (`GET /api/orders/7`):

```json
{"id":7,"createdAt":"2026-11-27T10:00:00Z","status":"PENDING","shipTitle":"Home","shipCity":"Ulaanbaatar","shipDistrict":"Sukhbaatar","shipAddressLine":"Peace Ave 1","shipPhone":"99112233","subtotal":59.98,"total":59.98,"itemCount":1,"items":[{"productId":10,"productName":"Mouse","unitPrice":29.99,"quantity":2,"lineTotal":59.98}],"cancellable":true}
```

Item names/prices and address fields are checkout snapshots. An empty history returns `200` with `"content":[]`, `"totalElements":0`. Cancellation is permitted only for `PENDING` and `CONFIRMED` and restores stock atomically; `SHIPPED`, `DELIVERED`, `CANCELLED` are not cancellable (`cancellable:false` in detail).

## Admin orders

All routes require ADMIN. List query: `status` is one of `PENDING`, `CONFIRMED`, `SHIPPED`, `DELIVERED`, `CANCELLED`; `email` is a trimmed case-insensitive **exact** match; `from`/`to` are inclusive UTC `yyyy-MM-dd` dates; `page` defaults to `0` (>=0) and `size` to `20` (1–100). Results sort `createdAt DESC, id DESC`. Invalid filters/range/pagination return `400` (malformed query values are rejected by Spring argument binding). No matches: `200` with empty `content`.

| Request (body after `=>`) | Success response example | Failure |
|---|---|---|
| `GET /api/admin/orders?status=PENDING&page=0&size=20` | `200` page of `AdminOrderSummary` below | `400` invalid filters/range/page, `403` non-admin |
| `GET /api/admin/orders/7` | `200` `AdminOrderDetail` below | `404` unknown ID, `403` non-admin |
| `PATCH /api/admin/orders/7/status` `=> {"status":"CONFIRMED","expectedStatus":"PENDING"}` (JSON, CSRF) | `200` `AdminOrderDetail` below with `"status":"CONFIRMED"` | `400` invalid/missing fields, `404` unknown ID, `409` transition/stale, `403` role/CSRF |

List response:

```json
{"content":[{"id":7,"createdAt":"2026-11-27T10:00:00Z","status":"PENDING","customerEmail":"nora@example.com","total":59.98}],"totalElements":1,"totalPages":1,"number":0,"size":20}
```

Detail response (`GET` or successful `PATCH`; the example is before the transition):

```json
{"id":7,"createdAt":"2026-11-27T10:00:00Z","status":"PENDING","customerEmail":"nora@example.com","customerName":"Nora Test","shipTitle":"Home","shipCity":"Ulaanbaatar","shipDistrict":"Sukhbaatar","shipAddressLine":"Peace Ave 1","shipPhone":"99112233","subtotal":59.98,"total":59.98,"items":[{"productId":10,"productName":"Mouse","unitPrice":29.99,"quantity":2,"lineTotal":59.98}]}
```

Only `PENDING → CONFIRMED/CANCELLED`, `CONFIRMED → SHIPPED/CANCELLED`, `SHIPPED → DELIVERED` are allowed; delivered/cancelled are terminal. `expectedStatus` must equal the locked current status. Stale updates return `409` ProblemDetail with `"code":"STALE_UPDATE","expectedStatus":"PENDING","currentStatus":"CONFIRMED"`. Disallowed transitions return `409` with `"code":"INVALID_TRANSITION","fromStatus":"PENDING","toStatus":"SHIPPED"`. Cancellation restores stock transactionally; stock-restoration failure returns `409`.

## Product and admin reviews

Public reads show only APPROVED reviews; mutations require a CUSTOMER session and CSRF, except admin moderation, which requires ADMIN and CSRF. Review `rating` is required 1–5; `comment` is nonblank, max 1000 characters. Only customers with a delivered order containing the product can create one review per product; create/update resets moderation to `PENDING`. Foreign update/delete returns `403`. An authenticated customer's own pending/rejected review can appear in `currentUserReview` but never in public `reviews` or aggregate counts.

| Request (body after `=>`) | Success response example | Failure |
|---|---|---|
| `GET /api/products/10/reviews` | `200` `ProductReviewsResponse` below | `404` inactive/missing product |
| `POST /api/products/10/reviews` `=> {"rating":5,"comment":"Great mouse"}` (JSON, CSRF) | `201` `ReviewResponse` below (`PENDING`) | `400` validation, `404` inactive/missing product, `409` duplicate/ineligible, `403` role/CSRF |
| `PUT /api/reviews/3` `=> {"rating":4,"comment":"Still good"}` (JSON, CSRF) | `200` `ReviewResponse` below with updated rating/comment and `PENDING` | `400` validation, `403` foreign/role/CSRF, `404` unknown ID |
| `DELETE /api/reviews/3` (no body, CSRF) | `204` empty body | `403` foreign/role/CSRF, `404` unknown ID |
| `GET /api/admin/reviews?status=PENDING&page=0&size=20` | `200` page of `ReviewResponse` below | `400` invalid status/page/size, `403` non-admin |
| `GET /api/admin/reviews/3` | `200` `ReviewResponse` below | `404` unknown ID, `403` non-admin |
| `PATCH /api/admin/reviews/3/publish` (no body, CSRF) | `200` `ReviewResponse` below with `"moderationStatus":"APPROVED"` | `404` unknown ID, `409` already approved, `403` role/CSRF |
| `PATCH /api/admin/reviews/3/hide` (no body, CSRF) | `200` `ReviewResponse` below with `"moderationStatus":"REJECTED"` | `404` unknown ID, `409` already rejected, `403` role/CSRF |

Example `GET /api/products/10/reviews` when there are no approved reviews (anonymous caller):

```json
{"productId":10,"summary":{"publishedReviewCount":0,"averageRating":null},"reviews":[],"currentUserReview":null,"reviewEligible":false}
```

Example `ReviewResponse` (returned by create, update, admin detail and admin moderation; public list only includes approved records):

```json
{"id":3,"productId":10,"customerId":2,"authorName":"Nora T.","rating":5,"comment":"Great mouse","moderationStatus":"PENDING","createdAt":"2026-11-27T10:00:00"}
```

Admin list filter `status` is optional (`PENDING`, `APPROVED`, `REJECTED`); `page=0` (>=0), `size=20` (1–100). Results sort `createdAt DESC, id DESC`. With no matches, `200` returns a page with `"content":[]`. Example response:

```json
{"content":[{"id":3,"productId":10,"customerId":2,"authorName":"Nora T.","rating":5,"comment":"Great mouse","moderationStatus":"PENDING","createdAt":"2026-11-27T10:00:00"}],"totalElements":1,"totalPages":1,"number":0,"size":20}
```

Publishing any non-APPROVED review sets `APPROVED`; hiding any non-REJECTED review sets `REJECTED`. No JSON body is accepted/needed for moderation. Check `src/test/java/mn/icode/` for endpoint verification, including `ProductApiControllerTest`, `CartApiControllerTest`, `OrderApiControllerTest`, `AdminOrderStatusControllerTest`, and review endpoint tests.

## Demo seed data (CAP-40)

An opt-in `demo` Spring profile (`mn.icode.demo.DemoDataInitializer`) wipes and
re-seeds a **deterministic** fixture on startup, so every endpoint above can be
demonstrated immediately from a fresh clone. Activate it with
`./mvnw spring-boot:run -Dspring-boot.run.profiles=demo` (or
`./scripts/reset-demo.sh`). It does **not** run under the default, `test`, or
`postgres-test` profiles.

| Entity | Seeded contents |
|---|---|
| Users | `admin@demo.shop` (`ADMIN`, `DemoAdmin123!`), `customer@demo.shop` (`CUSTOMER`, `DemoCustomer123!`), `reviewer@demo.shop` (`CUSTOMER`, `DemoReviewer123!`) |
| Categories | `Electronics`, `Books`, `Home & Kitchen`, `Fashion` |
| Products | 12 products across the 4 categories, varied prices/stock, searchable names — incl. one inactive (*Leather Wallet*) and one out-of-stock (*Smart Watch Series 5*) |
| Orders | 6 orders spanning `PENDING`, `CONFIRMED`, `SHIPPED`, `DELIVERED`, `CANCELLED` |
| Reviews | 2 `APPROVED`, 2 `PENDING` — plus a delivered product left unreviewed for the live moderation flow |

The full timed walkthrough is in [`docs/demo-script.md`](demo-script.md); the
requirement mapping and fresh-clone rehearsal are in
[`docs/demo-checklist.md`](demo-checklist.md).
