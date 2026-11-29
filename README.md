# nippon_spring_2026_ecommerce_project

For HTTP request/response examples and the verified API contract (products, cart, orders, admin orders, reviews, authentication, pagination and errors), see [API reference](docs/api.md).

## Web UI Routes (Thymeleaf)

The server-rendered UI uses a shared Thymeleaf layout (`templates/fragments/layout.html`) with role-aware navigation, flash messages, and a responsive stylesheet (`static/css/app.css`) that keeps keyboard focus visible and adapts at mobile breakpoints (max-width 60rem for the admin sidebar, 40rem for general layout).

| Route | Method | Access | View | Notes |
|---|---|---|---|---|
| `/` | GET | Public | `index` | Landing page; hero actions differ for anonymous vs signed-in users |
| `/login` | GET | Public | `login` | Shows failure message when `?error` is present, success message when `?logout` is present |
| `/login` | POST | Public | — | Spring Security form login; success → `/home`, failure → `/login?error` |
| `/register` | GET | Public | `register` | Registration form |
| `/register` | POST | Public | `register` / redirect | Validates input; on success flashes a message and redirects to `/login`; on duplicate email shows a form-level error; on unexpected failure shows an error flash |
| `/home` | GET | Authenticated | `home` | Product cards; empty state when no active products |
| `/products` | GET | Public | `products/list` | Browse active products with search, filters, sorting, and pagination (CAP-15) |
| `/products/{id}` | GET | Public | `products/detail` | Product detail with ordered image gallery, stock state, category, price, and published-review summary (CAP-16) |
| `/orders` | GET | Authenticated | `orders` | Current customer's orders table; empty state when none |
| `/dashboard` | GET | `CUSTOMER` only | `dashboard` | Account overview: recent orders, order status counts, cart summary, default address, review summary and review opportunities |
| `/checkout` | GET / POST | `CUSTOMER` only | `checkout` / redirect | Review cart and choose owned address; POST creates order and redirects to `/orders/{id}` |
| `/admin` | GET | `ADMIN` only | `admin/dashboard` | Stats cards and users table; empty state when no users |
| `/admin/categories` | GET | `ADMIN` only | `admin/categories` | JavaScript-driven category management page; renders the empty state when no categories exist |
| `/admin/products` | GET | `ADMIN` only | `admin/products` | JavaScript-driven product management page: create/edit products, manage images, toggle active state, adjust stock |
| `/admin/orders` | GET | `ADMIN` only | `admin/orders` | Filtered, paginated orders by customer email, status and UTC date range |
| `/admin/orders/{id}` | GET | `ADMIN` only | `admin/order-detail` | Customer, shipping and item snapshots, totals and current status |
| `/admin/users` | GET | `ADMIN` only | `admin/users` | Searchable, paginated user list |
| `/admin/users/{id}` | GET | `ADMIN` only | `admin/user-detail` | Account detail and enable/disable action |
| `/logout` | POST | Authenticated | — | Form in the navigation; redirects to `/login?logout` |

 Navigation differs by audience: anonymous users see *Sign in* / *Register*; authenticated customers additionally see *Shop*, *Products*, *My orders*, their email, and *Sign out*; admins get a single *Admin* link in the header plus a dedicated sidebar (`templates/fragments/admin-sidebar.html`) with *Dashboard*, *Products*, *Categories*, *Orders*, *Users*, and *Back to shop*. The active link is highlighted in both navigation areas; on screens at or below 60rem the admin sidebar becomes a horizontally scrollable navigation strip. Mutating requests require a CSRF token (Thymeleaf adds it automatically to `th:action` forms such as login, register, and sign out); `/api/auth/**` is CSRF-exempt; `/api/admin/**` requires both the `ADMIN` role and a valid CSRF token for mutations.

The catalog has two distinct entry points: **Shop** (`/home`) is the quick active-product list, while **Products** (`/products`) is the searchable catalog with filters, sorting, result count, active filter chips, and numbered pagination. Both render cards from `templates/fragments/product-card.html` with an image thumbnail, stock badge, price, and *View details* action. The admin product page has a breadcrumb, an *Add product* shortcut, inline stock editing, busy states, and a success flash.

### Admin category API

The category page is a JavaScript client (`static/js/admin-categories.js`). It loads and mutates categories through the JSON API below, reading the CSRF token from the layout's `<meta name="_csrf">` and `<meta name="_csrf_header">` tags and sending it as the `X-CSRF-TOKEN` header on every POST/PUT/DELETE.

| Route | Method | Success | Errors |
|---|---|---|---|
| `/api/admin/categories` | GET | `200`, JSON array `{"id", "name"}` sorted by name | `302` → `/login` (anonymous), `403` (`CUSTOMER`) |
| `/api/admin/categories` | POST | `201`, created `{"id", "name"}` | `400` invalid name, `409` duplicate name, `403` missing CSRF token or wrong role |
| `/api/admin/categories/{id}` | PUT | `200`, updated `{"id", "name"}` | `400` invalid name, `404` unknown id, `409` duplicate name |
| `/api/admin/categories/{id}` | DELETE | `204` no content | `404` unknown id, `409` category still referenced by products |

Errors use the shared `ProblemDetail` format described below. The page surfaces them as toast messages ("Category name already exists", "Category could not be deleted", …).

### Category management rules

- Category names are required, trimmed, and limited to 150 characters; the client validates empty input and the API answers invalid payloads with `400` plus field errors.
- Duplicate names are rejected case-insensitively with `409` ("A category named … already exists") instead of a raw database failure.
- The page and the API require the `ADMIN` role: anonymous users are redirected to `/login`, and `CUSTOMER` users receive `403 Forbidden` on both `/admin/categories` and `/api/admin/categories/**`.
- Mutations must carry the CSRF token: the JavaScript reads it from the layout's meta tags and sends it in the `X-CSRF-TOKEN` header; a request without a valid token is rejected with `403 Forbidden` before it reaches the controller. Login, register, and sign out keep Thymeleaf's automatic token injection.
- Deleting is safe: a category referenced by products is never removed — the API answers `409` with how many products must be reassigned first and the page shows an error toast. Unreferenced categories are deleted (`204`) and the list refreshes.
- Categories are listed alphabetically; the JavaScript client shows an empty state when no categories exist and reloads the table after every mutation.

### Admin product management

The page at `/admin/products` is linked from the admin sidebar. It uses `static/js/admin-products.js` and the protected JSON API below, reading the CSRF token from the layout meta tags and sending it as `X-CSRF-TOKEN`.

| Route | Method | Success | Errors |
|---|---|---|---|
| `/api/admin/products` | GET | `200`, JSON array of products | `403` wrong role |
| `/api/admin/products` | POST | `201`, created product | `400` invalid payload, `403` missing CSRF or wrong role |
| `/api/admin/products/{id}` | GET | `200`, product | `404` unknown id, `403` wrong role |
| `/api/admin/products/{id}` | PUT | `200`, updated product | `400` invalid payload, `404` unknown id |
| `/api/admin/products/{id}/toggle-active` | POST | `204` no content | `404` unknown id, `403` missing CSRF or wrong role |
| `/api/admin/products/{id}/adjust-stock` | POST | `204` no content | `400` missing quantity or stock below zero, `404` unknown id |
| `/api/admin/products/{productId}/images` | GET / POST | `200` / `201`, images | `400` invalid URL, `404` unknown product |
| `/api/admin/products/{productId}/images/order` | PUT | `204` no content | `400` invalid IDs, `404` unknown product or image |
| `/api/admin/products/{productId}/images/{imageId}` | DELETE | `204` no content | `404` unknown product or image |

The product table has no "Updated At" column because products do not store an update timestamp. The active-state and stock buttons use the same CSRF-protected API and refresh the table after each mutation.

### Admin users (CAP-33)

The ADMIN-only pages `/admin/users` and `/admin/users/{id}` provide search, pagination, account detail, and enable/disable actions. The dashboard links to the users page. Each row has a **View details** link in the Actions column; user names are plain text. The detail page shows the user's account and the **Disable user** or **Enable user** action, including mutation errors. Empty searches and invalid pagination display informative messages. The API returns only `id`, `firstName`, `lastName`, `email`, `role`, `enabled`, and `createdAt` (never passwords or addresses).

| Route | Method | Success | Errors |
|---|---|---|---|
| `/api/admin/users` | GET | `200`, paged user DTOs | `400` invalid page/size/query; `403` CUSTOMER |
| `/api/admin/users/{id}` | GET | `200`, user DTO | `404` unknown ID; `403` CUSTOMER |
| `/api/admin/users/{id}/enabled` | PATCH | `200`, updated user DTO | `400` missing/invalid `enabled`; `403` CUSTOMER or missing CSRF; `404` unknown ID; `409` self-disable or last enabled admin |

`GET /api/admin/users?query=example&page=0&size=20` searches case-insensitive substrings of first name, last name, and email. `page` is zero-based (default `0`); `size` defaults to `20` and must be 1–100. The query is trimmed, limited to 150 characters, and literal `%`/`_` characters are not wildcards. Results are ordered by `createdAt DESC, id DESC`; no matches return an empty `content` array. PATCH accepts only `{"enabled":false}` or `{"enabled":true}` and requires the CSRF header from the page's meta tags. Role changes are not supported. Disabling the current admin or the final enabled admin is refused; concurrent admin disables serialize on locked admin rows. A disabled account cannot log in, and its existing session is invalidated on the next request (including admin requests). Anonymous protected requests follow the existing login redirect.

### Admin orders (CAP-28)

| Route | Method | Success | Errors |
|---|---|---|---|
| `/api/admin/orders` | GET | `200`, paged `content` with `id`, `createdAt`, `status`, `customerEmail`, `total` and page metadata | `400` invalid range/page/size, `403` CUSTOMER |
| `/api/admin/orders/{id}` | GET | `200`, customer name/email, shipping address and item snapshots, subtotal, total and current status | `404` unknown order, `403` CUSTOMER |
| `/api/admin/orders/{id}/status` | PATCH | `200`, updated order detail | `400` invalid/missing fields, `403` CUSTOMER or missing/invalid CSRF, `404` unknown order, `409` invalid transition or stale update |

Optional list parameters: `email` (exact match, trimmed and case-insensitive), `status` (`PENDING`, `CONFIRMED`, `SHIPPED`, `DELIVERED`, `CANCELLED`), `from` and `to` (`yyyy-MM-dd`, inclusive UTC days), `page` (zero-based, default `0`), `size` (default `20`, max `100`). Results are ordered by `createdAt DESC, id DESC`. Empty results return `200` with empty `content`; the UI shows an empty state and keeps the selected filters when moving between pages. The detail uses stored checkout snapshots rather than current product/address values. The HTML pages and API require `ADMIN` (anonymous users are redirected to login); missing HTML details show a 404 page. Invalid date ranges show an inline error in the list UI.

### Admin order status transitions (CAP-29)

Only explicitly allowlisted admin transitions are accepted. The lifecycle mirrors the existing `OrderStatus` enum and CAP-27 cancellation rules:

| Current status | Allowed next statuses |
|---|---|
| `PENDING` | `CONFIRMED`, `CANCELLED` |
| `CONFIRMED` | `SHIPPED`, `CANCELLED` |
| `SHIPPED` | `DELIVERED` |
| `DELIVERED` | none (terminal) |
| `CANCELLED` | none (terminal) |

Same-status, backward, skipped/arbitrary, and terminal-state transitions are rejected with `409 Conflict`. Admin cancellation (`PENDING`/`CONFIRMED` → `CANCELLED`) restores stock using the CAP-27 rules: the order and products are locked, products are restored in ascending product-id order, and the whole update rolls back if a product is missing or stock would overflow.

The request must include both the target status and the status the admin last saw:

```http
PATCH /api/admin/orders/7/status
Content-Type: application/json
X-CSRF-TOKEN: <token>

{
  "status": "CONFIRMED",
  "expectedStatus": "PENDING"
}
```

`expectedStatus` enables stale-update detection. If another admin already changed the order, the API answers `409 Conflict` with `code: "STALE_UPDATE"`, `expectedStatus`, and `currentStatus` instead of overwriting the newer state. Invalid transitions answer `409 Conflict` with `code: "INVALID_TRANSITION"`, `fromStatus`, and `toStatus`. All errors use the shared `ProblemDetail` format.

The admin order detail page renders only the allowlisted next actions and sends them with `fetch()` using the CSRF token from the layout meta tags. Failed transitions display the structured title/detail/code in an alert region; stale updates offer a **Reload order** action. Terminal orders show a clear message instead of action buttons. The layout is responsive on desktop and mobile viewports.

UI evidence (seeded demonstration data): `docs/ui-evidence/admin-orders-desktop.png`, `docs/ui-evidence/admin-orders-mobile.png`, `docs/ui-evidence/admin-order-detail-desktop.png`, `docs/ui-evidence/admin-order-detail-mobile.png`.

Error pages for 403, 404, and 500 live in `templates/error/` and use the same layout. Representative mobile and desktop screenshots are attached to the pull request for UI changes (see CONTRIBUTING.md).

## Public Product REST API (CAP-14)

The public product REST API allows customers and anonymous users to browse active products and retrieve individual product details. Authentication is not required for GET requests.

### Endpoints

| Method | Endpoint | Description | Success | Errors |
|---|---|---|---|---|
| GET | `/api/products` | List active products with pagination | `200 OK` | `400` invalid pagination |
| GET | `/api/products/{id}` | Retrieve an active product by ID | `200 OK` | `404` product not found or inactive |

### Product listing

Example request:

```http
GET /api/products?page=0&size=10
```

Query parameters:

| Parameter | Default | Rules |
|---|---|---|
| `page` | `0` | Zero-based page index; must be 0 or greater |
| `size` | `10` | Number of products per page; must be between 1 and 50 |

Products are sorted by ID in ascending order. Only active products are returned.

The response uses Spring Data's paginated `Page` structure, including the product list in `content` and pagination metadata such as `totalElements`, `totalPages`, `number`, and `size`.

If no active products exist, the API returns `200 OK` with an empty `content` array.

### Product detail

Example request:

```http
GET /api/products/1
```

Example successful response:

```json
{
  "id": 1,
  "name": "Wireless Mouse",
  "description": "Ergonomic wireless mouse",
  "price": 29.99,
  "stockQuantity": 15,
  "active": true,
  "categoryId": 2,
  "categoryName": "Electronics"
}
```

The API returns `404 Not Found` when the product does not exist or is inactive. Inactive products are not exposed through the public API.

### Error handling

- `400 Bad Request`: Invalid pagination parameters, such as a negative page index or a page size outside 1–50.
- `404 Not Found`: Requested product does not exist or is inactive.
- `500 Internal Server Error`: Unexpected server failure.

Errors use the shared `ProblemDetail` format documented in the API Error Handling section below.

### Access rules

Both endpoints are publicly accessible without authentication. Product creation, updates, deletion, and inventory management remain restricted to their existing administrative endpoints.

## Customer Product Detail (CAP-16)

The detail page at `/products/{id}` is linked from each product card in `/home` and `/products`. It is public, like the browse page, and is rendered with `templates/products/detail.html` using the shared responsive layout.

| Element | Source | Empty or failure state |
|---|---|---|
| Product name, description, category, price | Active product record | Missing description shows "No description provided." |
| Image gallery | `ProductImageService.findByProductId`, ordered by `position ASC` | No images shows "No images available"; the first image is the primary image and the rest are thumbnails in order |
| Stock state | `stockQuantity` from the active product | `0` shows "Out of stock" / "Currently unavailable."; positive stock shows "In stock: N" |
| Review summary | Reviews with `moderationStatus = APPROVED` for the product | No published reviews shows "No published reviews yet."; otherwise shows the average rating out of 5 and the published review count |

Only active products can be opened. A missing or inactive product returns `404 Not Found` and renders `error/404` for browser requests; inactive products never render as purchasable products. Pending and rejected reviews are excluded from the published-review summary. The public REST API detail endpoint keeps the `ProductResponse` shape documented above and applies the same active-product rule.

The two-column layout stacks on screens at or below `40rem`. Desktop and mobile screenshots for this page are stored in `docs/ui-evidence/product-detail-desktop.png` and `docs/ui-evidence/product-detail-mobile.png`.

## Customer Product Reviews (CAP-31)

Customers can create, update, and delete their own review for a product on the product detail page (`/products/{id}`) or through the JSON API below. Visitors and customers can read published reviews.

### Endpoints

| Method | Endpoint | Description | Success | Errors |
|---|---|---|---|---|
| GET | `/api/products/{productId}/reviews` | List published reviews, the aggregate summary, and the current customer's own review | `200` | `404` unknown/inactive product |
| POST | `/api/products/{productId}/reviews` | Create a review for the product | `201` | `400` validation, `403` missing CSRF/role, `409` duplicate or ineligible |
| PUT | `/api/reviews/{reviewId}` | Update the authenticated customer's own review | `200` | `400` validation, `403` missing CSRF/role/not owner, `404` not found |
| DELETE | `/api/reviews/{reviewId}` | Delete the authenticated customer's own review | `204` | `403` missing CSRF/role/not owner, `404` not found |

The GET response is a `ProductReviewsResponse` with `productId`, a `summary` (`publishedReviewCount`, `averageRating`), `reviews` (APPROVED only), `currentUserReview` (the caller's own review at any moderation state, or `null`), and `reviewEligible`.

### Rules

- **Moderation visibility (CAP-07):** only reviews with `moderationStatus = APPROVED` are publicly listed or included in the average/count. Pending and rejected reviews are hidden.
- Newly created and edited reviews reset to `PENDING` and remain hidden until approved.
- **Rating & content validation:** rating is required and between 1 and 5; the comment is required (non-blank) and at most 1000 characters. Invalid input returns `400` with field errors.
- **One review per customer per product:** enforced by the `uq_review_customer_product` database constraint and a service-level check; a second create attempt returns `409 Conflict`.
- **Approved eligibility (CAP-26):** a customer may only create a review when they have a `DELIVERED` order containing the product; otherwise the request returns `409 Conflict`.
- **Ownership:** update and delete verify the review belongs to the authenticated customer; foreign edits/deletes return `403 Forbidden`.
- **Authentication & CSRF:** mutations require the `CUSTOMER` role and a valid CSRF token; anonymous requests are redirected to `/login` and missing/invalid CSRF tokens return `403`.

### UI

The product detail page shows the average rating and published review count, the list of approved reviews (author display name, star rating, date, and comment), and — for signed-in customers — a create form (eligible customers), an edit/delete form (customers who already reviewed), or a clear eligibility note. All mutations use CSRF-protected `fetch()` requests and surface structured error messages. Empty and failure states are handled without breaking the layout, and the page is responsive across desktop and mobile viewports.

Automated coverage lives in `ReviewApiIntegrationTest` (listing, moderation filtering, eligibility, validation, duplicates, ownership, CSRF/authentication, and detail-page rendering) and `CustomerReviewServiceTest` (service-level create/update/delete and ownership rules).


## Customer Marketplace Activity Dashboard

The dashboard at `/dashboard` (rendered by `templates/dashboard.html`) gives an authenticated customer a single overview of their marketplace activity, aggregating data from the existing orders, cart, addresses, and reviews modules. A JSON equivalent is exposed at `GET /api/dashboard`.

### Summary sections

| Section | Source | Empty state |
|---|---|---|
| Recent orders | Latest orders of the authenticated customer (newest first), with number, date, total, status, and a link to `/orders/{id}` | "No orders yet — Browse products" |
| Order status counts | Counts of the customer's orders grouped by `PENDING`, `CONFIRMED`, `SHIPPED`, `DELIVERED`, `CANCELLED` | Every status shown with a zero count |
| Cart summary | Item count, total quantity, and subtotal (current prices) from the customer's active cart, with a link to `/cart` | "Your cart is empty — Start shopping" |
| Default address | The customer's default shipping address, with a link to `/addresses` | "No default address set — Add an address" |
| Review summary | The customer's submitted reviews grouped by moderation state (total, approved, pending, rejected) | "No reviews yet" |
| Review opportunities | Delivered products the customer has not reviewed yet, each linking to `/products/{id}` to write a review | "No reviews yet" / "All delivered items reviewed" |

Review opportunities follow the CAP-31/CAP-26 eligibility rule: a product appears only when it is in a `DELIVERED` order and the customer has no review for it yet.

### Rules

- **Strict owner scoping:** every query is keyed on the authenticated customer's id. A customer can never see another customer's orders, cart, address, reviews, or review opportunities, and client-supplied identifiers are ignored.
- **Authentication & authorization:** `/dashboard` and `/api/dashboard` require the `CUSTOMER` role. Anonymous requests redirect to `/login`; `ADMIN` receives `403`.
- **Empty and failure states:** a brand-new customer sees actionable empty states in every section; missing carts and missing default addresses are represented as zero/`null` without errors.

### Response shape

`GET /api/dashboard` returns a `DashboardSummary` with `recentOrders`, `orderStatusCounts` (one entry per status), `cartSummary`, `defaultAddress` (or `null`), `reviewSummary`, and `reviewOpportunities`.

Automated coverage lives in `DashboardServiceTest` (owner-scoped metric building, empty state, and authorization) and `DashboardIntegrationTest` (populated dashboard, strict owner isolation, empty state, and unauthenticated/unauthorized access).


## Customer Cart REST API (CAP-18)

The customer cart REST API allows authenticated customers to retrieve
their own cart, including cart items, current product prices,
availability, line totals, and subtotal.

### Endpoints

| Method | Endpoint | Description | Success | Errors |
|---|---|---|---|---|
| GET | `/api/cart` | Retrieve the authenticated customer's cart | `200 OK` | `302` anonymous user, `403` access denied, `500` unexpected failure |
| POST | `/api/cart/items` | Add a product to the authenticated customer's cart | `200 OK`, updated cart in the GET response format | `400` invalid request, `404` missing product, `409` unavailable/insufficient stock, `403` missing CSRF or forbidden account, `302` anonymous user |
| PATCH | `/api/cart/items/{itemId}` | Change the quantity of an owned item | `200 OK`, updated cart | `400` missing/nonpositive quantity, `404` missing/foreign item, `409` inactive product or insufficient stock, `403` invalid/missing CSRF or forbidden account, `302` anonymous user with valid CSRF |
| DELETE | `/api/cart/items/{itemId}` | Remove an owned cart item | `200 OK`, updated cart | `404` missing, foreign, or already deleted item, `403` invalid/missing CSRF or forbidden account, `302` anonymous user with valid CSRF |

### Responsive cart page and availability rules (CAP-22)

Authenticated customers can open `/cart` from the navigation. The page renders the owned cart from the server, including **current** product prices, quantity, line totals, and subtotal. Empty carts show a Continue shopping link. On narrow screens, cart rows become labelled cards; on wider screens they remain a table. Only customers may open the page or use cart mutations.

Add from product pages, change quantity with the cart's +/− buttons, and remove an item with Remove. These operations use the CSRF-protected JSON API without a page reload. PATCH accepts `{"quantity":2}` for an existing cart **item ID** (not a product ID); quantity must be positive and cannot exceed current stock. The server resolves ownership from the logged-in customer and returns the updated `CartResponse`. Inactive products cannot be updated. Product stock is not reserved by cart operations.

If stock drops below the stored quantity or a product becomes inactive, the item remains visible with an unavailable warning and can still be removed. Quantity buttons are disabled for unavailable items. A stock/availability conflict refreshes the displayed cart from the server and announces the change; failed requests keep existing rows and totals, display an error and allow retry. In-flight operations show a loading message; deleting the last item reveals the empty state and moves keyboard focus to Continue shopping. The subtotal continues to include unavailable items, as in `GET /api/cart`.

Integration tests cover stale stock, inactive products, current database prices, quantity validation, ownership, authentication/authorization, and CSRF. Cart-page desktop and mobile evidence: `docs/ui-evidence/cart-cap22-desktop.png` and `docs/ui-evidence/cart-cap22-mobile.png`.
### Add an item (CAP-19)

From the product detail, product list, or shop home page, *Add to cart* sends a JSON request without reloading the page. The detail page accepts a quantity; the list and home buttons add one. The page reads the CSRF token and header name from the layout's `_csrf` and `_csrf_header` meta tags and shows an accessible success or error message. An out-of-stock item has its add button disabled; the server always checks the latest stock and active state again.

Desktop and mobile evidence of the product detail's successful add feedback is in `docs/ui-evidence/cart-add-desktop.png` and `docs/ui-evidence/cart-add-mobile.png`.

```http
POST /api/cart/items
Content-Type: application/json
X-CSRF-TOKEN: <token from the rendered page>

{"productId":10,"quantity":2}
```

Both fields are required and must be positive integers. The response is the updated cart (`cartId`, `items`, and `subtotal`, as shown below). If no cart exists, it is created on the first successful addition. Adding a product already in the cart increases its existing quantity rather than creating another item; the **combined** quantity must not exceed the product's current stock. Concurrent additions for the same customer are serialized. Cart additions do not reserve or decrease stock. The server derives cart ownership from the signed-in customer; the request cannot choose another user's cart.

Invalid or missing fields return `400` with field errors. A nonexistent product returns `404`; an inactive or out-of-stock product, or a quantity exceeding stock, returns `409`. A disabled/deleted customer, an ADMIN, or a request without a valid CSRF token returns `403`. An anonymous request follows the existing sign-in redirect (`302` to `/login`). API errors returned by the controller follow the shared `ProblemDetail` format.

### Remove a cart item (CAP-21)

The cart page allows authenticated customers to remove
individual cart items without reloading the page.
The JavaScript client (`static/js/add-to-cart.js`) sends
a DELETE request with the CSRF token from the shared layout.

Example request:

```http
DELETE /api/cart/items/1
Accept: application/json
X-CSRF-TOKEN: <token from the rendered page>
```

The `itemId` path parameter identifies the cart item,
not the associated product. No request body is required.

A successful deletion returns `200 OK` with the updated
cart in the existing `CartResponse` format.

Example successful response:

```json
{
  "cartId": 1,
  "items": [
    {
      "id": 2,
      "productId": 11,
      "productName": "Pen",
      "quantity": 3,
      "unitPrice": 3.00,
      "available": true,
      "lineTotal": 9.00
    }
  ],
  "subtotal": 9.00
}
```

#### Deletion rules

- Only authenticated customers with the `CUSTOMER` role
  can delete cart items.
- Cart ownership is resolved from the authenticated customer.
- Customers cannot delete items belonging to another cart.
- Missing, foreign, and already deleted items return
  `404 Not Found`.
- Repeated deletion does not modify other cart items.
- Missing or invalid CSRF tokens return `403 Forbidden`.
- Disabled or missing customer accounts and users without
  the required role receive `403 Forbidden`.
- Anonymous requests with valid CSRF tokens are redirected
  to `/login`.
- Unavailable products can still be removed from the cart.
- Removing an item does not modify product stock.
- The subtotal is recalculated on the server using
  current product prices.

#### Empty cart response

Removing the last item preserves the existing cart record
and returns an empty items array with a zero subtotal.

```json
{
  "cartId": 1,
  "items": [],
  "subtotal": 0
}
```

#### Frontend behavior

- Removes the deleted row without reloading the page.
- Updates the displayed cart subtotal using the API response.
- Displays the empty cart state when the last item is removed.
- Prevents overlapping cart quantity and deletion requests
  within the same page.
- Moves keyboard focus to the next remaining Remove button,
  the previous button if necessary, or Continue shopping
  when the cart becomes empty.
- Displays accessible success and error messages.
- Preserves the displayed cart on rejected requests and
  restores the Remove button so the customer can retry.

#### Automated deletion tests

- `CartServiceTest`: Successful deletion, subtotal calculation,
  last item deletion, ownership protection, and repeated deletion.
- `CartApiControllerTest`: Database deletion, empty cart response,
  foreign item protection, repeated deletion, missing and invalid
  CSRF tokens, ADMIN access protection, and unauthenticated access.

### Retrieve current cart

Example request:

```http
GET /api/cart
```

Example successful response:

```json
{
  "cartId": 1,
  "items": [
    {
      "id": 1,
      "productId": 10,
      "productName": "Notebook",
      "quantity": 2,
      "unitPrice": 12.50,
      "available": true,
      "lineTotal": 25.00
    },
    {
      "id": 2,
      "productId": 11,
      "productName": "Pen",
      "quantity": 3,
      "unitPrice": 3.00,
      "available": true,
      "lineTotal": 9.00
    }
  ],
  "subtotal": 34.00
}
```

### Response fields

| Field | Description |
|---|---|
| `cartId` | ID of the authenticated customer's cart; null if no cart exists |
| `items` | Cart items ordered by ID in ascending order |
| `id` | Cart item ID |
| `productId` | ID of the associated product |
| `productName` | Current product name |
| `quantity` | Quantity stored in the cart item |
| `unitPrice` | Current product price from the database |
| `available` | Whether the product is active and has sufficient stock |
| `lineTotal` | Current unit price multiplied by quantity |
| `subtotal` | Sum of all cart item line totals |

### Pricing and availability rules

- Product prices are retrieved from PostgreSQL.
- All monetary calculations use `BigDecimal`.
- Line totals are calculated as `unitPrice × quantity`.
- The subtotal is calculated as the sum of all line totals.
- Product price changes are reflected in subsequent cart requests.
- A product is available only when it is active and its stock
  quantity is greater than or equal to the cart item quantity.
- Inactive products and products with insufficient stock remain
  visible in the cart with `available: false`.
- Unavailable items are included in the displayed subtotal.
- Reading the cart does not modify product stock or reserve inventory.

### Empty cart

If the authenticated customer does not have a cart, the API returns
`200 OK` with the following response:

```json
{
  "cartId": null,
  "items": [],
  "subtotal": 0
}
```

If an existing cart contains no items, its cart ID is returned with
an empty items array and a subtotal of zero.

A GET request does not automatically create a cart.

### Access rules

- The endpoint requires the `CUSTOMER` role.
- The current customer is resolved from Spring Security authentication.
- Cart ownership is determined on the server.
- The endpoint does not accept user IDs or cart IDs as ownership selectors.
- Supplied `userId` or `cartId` query parameters do not override
  the authenticated customer.
- Customers cannot retrieve another customer's cart.
- Anonymous users are redirected to `/login`.
- Users without the required role receive `403 Forbidden`.

### Error handling

- `302 Found`: Unauthenticated request redirected to `/login`.
- `403 Forbidden`: Insufficient permissions or the authenticated
  customer's account no longer exists.
- `500 Internal Server Error`: Unexpected server failure.

Exceptions handled by the controller use the shared `ProblemDetail`
format documented in the API Error Handling section below.

### Automated tests

The cart service and endpoint are covered by:

- `CartServiceTest`: Unit tests for cart retrieval, pricing,
  availability, subtotal calculation, empty carts, and missing customers.
- `CartApiControllerTest`: PostgreSQL integration tests for
  authentication, authorization, cart ownership, current database
  prices, empty carts, availability, and error responses.

CAP-18 introduces no UI changes. Cart item deletion
and its associated UI behavior are documented under CAP-21.

## Customer Delivery Addresses

Authenticated customers manage their own delivery addresses on `/addresses` or through
`/api/addresses`. Both create and update require the same fields needed at checkout:

| JSON field | Create and update rule |
|---|---|
| `title` | Required, nonblank, at most 100 characters |
| `city` | Required, nonblank, at most 100 characters |
| `district` | Required, nonblank, at most 100 characters |
| `addressLine` | Required, nonblank, at most 200 characters |
| `phone` | Required, nonblank, at most 20 characters |
| `defaultAddress` | Optional boolean |

`POST /api/addresses` creates an address and `PUT /api/addresses/{id}` updates one;
both accept JSON and return the saved address with `200 OK`. A missing or blank required
field returns `400 Bad Request` with a `ProblemDetail` response containing field errors,
for example `"errors": {"district": "District is required", "phone": "Phone is required"}`.
The `/addresses` form shows the same errors beside the invalid fields. Addresses saved
before these requirements were enforced must be completed before they can be used at checkout.

## Transactional Order Creation and Snapshots (CAP-24)

The checkout service creates an order, order item snapshots,
and a delivery address snapshot in a single database transaction.
Cart items are cleared only as part of a successful checkout.

### Service contract

Order creation is implemented in `CheckoutService`:

```java
Order checkout(String email, Long deliveryAddressId)
```

| Parameter | Description |
|---|---|
| `email` | Customer email supplied by the authenticated application context |
| `deliveryAddressId` | ID of a delivery address owned by the customer |
| Return value | Created `Order` with its generated ID and snapshots |

The service resolves the customer, cart, products, and delivery
address from PostgreSQL. The caller must supply the authenticated
customer's email rather than an arbitrary client-provided identity.

Client-provided prices, subtotals, and totals are not accepted.

### Checkout rules

- The customer account must exist, be enabled, and have the
  `CUSTOMER` role.
- The delivery address ID must be a positive integer.
- The delivery address must belong to the customer.
- The delivery address must contain a nonblank city, district,
  address line, and phone number.
- The customer must have a nonempty cart.
- Every product in the cart must be active.
- Every cart item quantity must be positive.
- Every cart item quantity must be within current available stock.
- Stock is checked and decremented while holding a database row lock on each product.
- All validation rules are checked again during order creation.
- If any cart item is invalid, the entire checkout is rejected.
- Newly created orders have the `PENDING` status.

### Server-side pricing

All monetary calculations use `BigDecimal`.

- Unit prices are retrieved from current product records.
- Line totals are calculated as `unitPrice × quantity`.
- Line totals are rounded to two decimal places using
  `RoundingMode.HALF_UP`.
- The subtotal is calculated as the sum of all order item line totals.
- The order total equals the subtotal.
- Taxes, discounts, and delivery fees are not implemented in CAP-24.

Example calculation:

| Product | Unit price | Quantity | Line total |
|---|---:|---:|---:|
| Notebook | 12.50 | 2 | 25.00 |
| Pen | 3.00 | 3 | 9.00 |
| Subtotal | | | 34.00 |
| Total | | | 34.00 |

Product price changes made before checkout are reflected in
the newly created order.

### Order snapshots

Order information is copied into the `orders` and `order_items`
tables rather than calculated dynamically from current product
or address records.

| Snapshot | Stored fields |
|---|---|
| Order | Customer, subtotal, total, status, timestamps |
| Product | Product ID, product name, unit price |
| Order item | Quantity, line total |
| Delivery address | Title, city, district, address line, phone |

Product and delivery address snapshots remain independent of
their original records.

Subsequent changes to product names, product prices, or customer
addresses do not change existing order snapshots.

Deleting the original delivery address does not remove the
delivery address snapshot stored in the order.

### Snapshot immutability

Persisted order snapshots are protected at the entity and
JPA mapping levels.

- Snapshot columns use `updatable = false`.
- Persisted order ownership cannot be changed through entity setters.
- Persisted delivery address snapshots cannot be modified.
- Order items cannot be added to an already persisted order.
- The order item collection is exposed as an unmodifiable list.
- Persisted order totals cannot be recalculated.
- Persisted order items cannot be reassigned through `setOrder()`.
- Order status remains editable for future order management.
- The `updatedAt` timestamp remains editable through the
  entity lifecycle callback.

These protections apply to ordinary application-level entity
operations. Direct SQL modifications and explicit repository
deletions are not prevented by these mappings.

### Transactional behavior

`CheckoutService.checkout()` uses Spring's `@Transactional`
annotation.

The checkout operation performs the following steps:

1. Resolve and lock the customer account.
2. Retrieve the customer's cart and cart items.
3. Retrieve and validate the owned delivery address.
4. Lock products in ascending product ID order, then validate availability and quantities.
5. Create the order and delivery address snapshot.
6. Create order item snapshots.
7. Calculate the subtotal and total.
8. Decrement stock and persist the order and associated order items.
9. Delete the purchased cart items.
10. Commit the transaction.

Order creation and cart clearing participate in the same
transaction.

If a runtime exception or database persistence failure occurs,
the transaction is rolled back. No partial order is retained,
and deleted cart items are restored.

### Cart clearing and concurrency

- Only the purchasing customer's cart items are deleted.
- The existing cart record is preserved.
- Other customers' carts remain unchanged.
- Checkout and existing cart mutations for the same customer
  are serialized using a pessimistic customer-row lock.
- Repeating checkout after the cart has been cleared is rejected
  because the cart is empty.

Product rows are locked in ascending product ID order during checkout, and
stock is decremented in the same transaction as order creation and cart
clearing. Inventory and product edits use the same product-row lock. Two
customers competing for the last unit cannot both succeed: the second
checkout sees the committed stock and receives a conflict. A failed
checkout restores all stock decrements, leaves the cart intact, and does
not create an order. The preflight checkout validation is informational;
the locked service check is authoritative under concurrency.

### Failure handling

The checkout service uses the project's existing exception types.

| Exception | Condition | HTTP mapping when handled by the existing exception handler |
|---|---|---|
| `IllegalArgumentException` | Missing or invalid delivery address ID | `400 Bad Request` |
| `AccessDeniedException` | Missing, disabled, or unauthorized customer account | `403 Forbidden` |
| `ResourceNotFoundException` | Missing or foreign delivery address | `404 Not Found` |
| `ConflictException` | Empty cart, incomplete address, inactive product, invalid quantity, or insufficient stock (including concurrent purchases) | `409 Conflict` |
| Unexpected exception | Database or internal failure | `500 Internal Server Error` |

Failed checkout operations do not create partial orders or
permanently clear cart items.

### Automated tests

`CheckoutServiceIntegrationTest` contains 29 PostgreSQL
integration tests covering:

- Successful order and order item persistence.
- Server-side subtotal and total calculations.
- Delivery address snapshot persistence.
- Cart clearing, stock decrement, and preservation of the cart record.
- Concurrent checkouts for the last unit, opposite cart order, and rollback of earlier decrements when a later product fails.
- Protection of other customers' carts.
- Missing and empty carts.
- Missing, invalid, foreign, and incomplete delivery addresses.
- Inactive products and insufficient stock.
- Disabled, unauthorized, and nonexistent customer accounts.
- Current database prices.
- Quantities equal to available stock.
- Product snapshot independence after product updates.
- Delivery address snapshot independence after updates and deletion.
- Repeated checkout rejection.
- Rollback on database persistence failure.
- Rollback after order persistence and cart deletion.
- Rollback when cart clearing fails.
- Persisted snapshot immutability.
- Order ownership protection.
- Order item collection and total protection.
- Order status updates without changing snapshots.

Run the checkout integration tests:

```bash
./mvnw -Dtest=CheckoutServiceIntegrationTest test
```

The tests use the `postgres-test` profile and explicit
transaction boundaries to verify committed database changes
and transaction rollback.

Test cleanup removes only records created by the tests.

### Scope

CAP-24 implements transactional order creation at the service
layer. It does not introduce a new REST endpoint or modify
the existing checkout UI.

Payment processing, inventory deduction, order confirmation
UI, and order management workflows are outside the scope
of this implementation.

No additional mobile or desktop screenshots are required
because CAP-24 introduces no UI changes.

## Concurrent Checkout Inventory (CAP-25)

Checkout acquires pessimistic write locks on product rows in ascending
product ID order. Because cart items eagerly load products, the locked
products are refreshed from the database before stock and price checks.
Each successful checkout decrements stock within the same transaction as
order persistence and cart clearing. Product edits and inventory adjustments
also acquire a product-row lock before changing the record.

If the stock is insufficient or a product becomes inactive, checkout throws
`ConflictException` (HTTP 409 for API callers). All prior stock changes in
that checkout roll back along with the order and cart changes. Concurrent
customers competing for the final unit are covered by a PostgreSQL
integration test, as are multi-product rollback and stock restoration after
cart deletion fails. Run the integration tests with:

```bash
./mvnw -Dtest=CheckoutServiceIntegrationTest test
```

This service-only change does not add a checkout HTTP endpoint or UI.

### Checkout page wiring (follow-up)

The non-empty cart page links to `GET /checkout`, which shows a read-only cart summary and the customer's delivery addresses, including empty-cart and missing-address states. Cart changes are made on `/cart`. `POST /checkout` requires the `CUSTOMER` role, a CSRF token, and `deliveryAddressId` from an owned address. The page first shows preflight validation errors without saving anything, then calls the transactional `CheckoutService.checkout(email, deliveryAddressId)`, which rechecks the cart, ownership, price and stock under locks. On success the customer is redirected to `/orders/{id}`; validation or service conflicts are displayed on the checkout page with the cart and address options restored. CUSTOMER order details provide the confirmation; there is no `/orders/confirmation` route. ADMIN receives `403`, and anonymous users are redirected to login. Client prices and totals are never accepted from the form.

UI evidence: `docs/ui-evidence/checkout-desktop.png` and `docs/ui-evidence/checkout-mobile.png`.

## Customer Order Cancellation (CAP-27)

Customers can cancel their own orders before shipment.
Cancellation restores purchased quantities to inventory
within a single database transaction.

### Cancellation Eligibility

| Order Status | Cancellation Allowed |
|---|---|
| PENDING | Yes |
| CONFIRMED | Yes |
| SHIPPED | No |
| DELIVERED | No |
| CANCELLED | No |

Cancellation eligibility is centralized in
`OrderStatus.isCancellable()`.

### REST API

POST /api/orders/{id}/cancel

Requirements:
- Authenticated customer account.
- Enabled customer account.
- Ownership of the requested order.
- Valid CSRF token.
- Eligible order status.

No request body is required.

| HTTP Status | Description |
|---|---|
| 204 No Content | Order cancelled successfully |
| 403 Forbidden | Unauthorized role, disabled account, or invalid CSRF token |
| 404 Not Found | Order does not exist or belongs to another customer |
| 409 Conflict | Ineligible status, repeated cancellation, or inventory restoration failure |

Unauthenticated requests with valid CSRF tokens redirect
to the login page.

The order detail API also exposes a `cancellable` boolean
indicating whether the current order status allows cancellation.

### Web UI

POST /orders/{id}/cancel

The customer order detail page displays a Cancel Order
button only for eligible orders.

- Confirmation is required before submitting cancellation.
- Successful cancellation redirects to the order detail
  page with a success message.
- Failed cancellation displays an error message.
- Cancelled orders remain visible in order history.
- The cancellation button is hidden for ineligible orders.

### Inventory Restoration and Transaction Safety

- Cancellation executes within a single transaction.
- Customer, order, and product records are protected
  using pessimistic write locks.
- Products are locked in ascending product ID order.
- Purchased quantities are restored to current inventory.
- Inactive products remain inactive after restoration.
- Missing products and stock overflow cause cancellation
  to fail.
- Inventory changes are rolled back if restoration fails.
- Repeated and concurrent cancellation requests cannot
  restore inventory more than once.
- Historical order items, prices, totals, and shipping
  snapshots remain unchanged.
- Cancellation does not return products to the shopping cart.

### Existing Order Compatibility

Inventory restoration assumes that cancellable orders
were created using the CAP-25 inventory decrement workflow.

Existing orders created before CAP-25 must be checked
before enabling cancellation in environments containing
legacy order data.

### Automated Tests

```bash
./mvnw test -Dtest=OrderServiceTest,OrderCancellationIntegrationTest,OrderApiControllerTest,OrderPageControllerTest
```

Test coverage includes:

- Eligible and ineligible order statuses.
- Customer ownership and authorization.
- Multiple product inventory restoration.
- Repeated and concurrent cancellation.
- Inactive and missing products.
- Stock overflow protection.
- Transactional rollback.
- REST API response codes.
- Web UI visibility and feedback.
- CSRF protection.

## CAP-30: Checkout Rollback, Tampering, and Race Tests

Automated tests verify checkout and order integrity under
invalid requests, transaction failures, and concurrent operations.

### Test Coverage

- Client-supplied prices and totals cannot override server pricing.
- Checkout rejects delivery addresses belonging to another customer.
- Checkout rejects inactive products.
- Concurrent checkout prevents overselling available stock.
- Products are locked in a consistent order during checkout.
- Failed checkout rolls back inventory changes, order persistence,
  and cart deletion.
- Concurrent customer cancellation and admin shipping cannot both succeed.
- Cancellation restores stock exactly once.
- Shipping prevents subsequent customer cancellation.
- Order items, totals, ownership, and delivery snapshots remain unchanged
  during concurrent status transitions.

### Running Tests

PostgreSQL integration tests:

```bash
./mvnw test -Dtest=CheckoutServiceIntegrationTest,OrderCancellationIntegrationTest
```

Checkout web request tampering tests:

```bash
./mvnw test -Dtest=CheckoutWebTest
```

Full regression suite:

```bash
./mvnw test
```

The PostgreSQL integration tests use the `postgres-test` profile.

HTTP request tampering is tested using MockMvc, while persisted
pricing and transaction integrity are verified using PostgreSQL
integration tests.

No API contracts or UI components were changed.

## API Error Handling

Controller-handled API exceptions use Spring `ProblemDetail` responses. Authentication endpoints with plain-text responses and redirects/CSRF failures generated by Spring Security are exceptions; see [API reference](docs/api.md#authentication-csrf-and-errors).

### Validation Error — 400 Bad Request

Returned when request data fails validation.

Example:

{
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more fields are invalid.",
  "errors": {
    "email": "Email must be valid",
    "password": "Password is required"
  }
}

### Forbidden — 403 Forbidden

Returned when the user does not have permission to access a resource.

Example:

{
  "title": "Forbidden",
  "status": 403,
  "detail": "You do not have permission to access this resource."
}

### Resource Not Found — 404 Not Found

Returned when the requested resource does not exist.

Example:

{
  "title": "Resource not found",
  "status": 404,
  "detail": "The requested resource was not found."
}

### Conflict — 409 Conflict

Returned when the request conflicts with existing data, such as registering an email address that is already registered.

Example:

{
  "title": "Conflict",
  "status": 409,
  "detail": "Email is already registered"
}

### Internal Server Error — 500

Returned when an unexpected server error occurs.

Example:

{
  "title": "Internal server error",
  "status": 500,
  "detail": "An unexpected error occurred."
}

Internal exception messages, stack traces, SQL errors, and other sensitive implementation details are not exposed in API responses.
