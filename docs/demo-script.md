# Final Demonstration Script (CAP-40)

A step-by-step, time-boxed walkthrough for the repeatable final demonstration.
It covers **every** required acceptance scenario: both roles and RBAC, search &
browse, cart with stock validation, checkout, the order transition/cancellation
rule, review moderation, both dashboards, and at least one rejected invalid
operation.

- **Total time:** ~15 minutes (minute markers below are targets, not hard limits).
- **Base URL:** `http://localhost:8080`
- **Credentials** (seeded by the `demo` profile — see
  [Reset procedure](#0-reset-procedure--prerequisites)):

  | Role | Email (login username) | Password |
  |---|---|---|
  | ADMIN | `admin@demo.shop` | `DemoAdmin123!` |
  | CUSTOMER | `customer@demo.shop` | `DemoCustomer123!` |
  | CUSTOMER (reviewer) | `reviewer@demo.shop` | `DemoReviewer123!` |

- **Canonical ids** below assume a **fresh reset** (drop + recreate database).
  If you re-seed without dropping, auto-increment ids may differ; use the
  search/API calls shown instead of hard-coding ids.

---

## 0. Reset procedure & prerequisites

1. Install JDK 25 and PostgreSQL (or Docker — see the top-level `README.md`).
2. Reset and launch in one command:

   ```bash
   # Docker (recommended)
   ./scripts/reset-demo.sh            # or .\scripts\reset-demo.ps1 on Windows

   # ...or, with a local PostgreSQL installation (no Docker):
   psql -U postgres -c "DROP DATABASE IF EXISTS ecommerce; CREATE DATABASE ecommerce;"
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
   ```

3. Wait for the log banner `Demo data seeded (profile 'demo').` — this confirms
   Flyway migrated and the deterministic fixture is in place. The app serves on
   `http://localhost:8080`.

To re-run from scratch at any time: stop the server, repeat step 2. The `demo`
profile wipes and re-seeds the exact same fixture on every startup, so the demo
is always identical.

---

## 1. (00:00–02:00) Both roles — login & RBAC separation

**Goal:** show two roles, distinct navigation, and clean `403` separation.

1. Open `http://localhost:8080/` — anonymous landing page (Sign in / Register).
2. **Log in as CUSTOMER** (`http://localhost:8080/login`):
   - `customer@demo.shop` / `DemoCustomer123!`
   - **Expected:** redirect to `/home`; header shows *Shop*, *Products*, *My
     orders*, the customer's email, and *Sign out*. There is **no** *Admin* link.
3. Browse to `http://localhost:8080/admin` while still the customer.
   - **Expected:** `403 Forbidden` page (customer is authenticated but not admin).
4. **Sign out**, then **log in as ADMIN**:
   - `admin@demo.shop` / `DemoAdmin123!`
   - **Expected:** redirect to `/home`; header now shows an *Admin* link (plus a
     dedicated admin sidebar on `/admin/**` pages).
5. Open `http://localhost:8080/admin`.
   - **Expected:** admin dashboard renders (stats cards + recent orders/reviews).

**Talking points:** only `CUSTOMER` and `ADMIN` exist (no `SELLER`); role checks
are enforced by Spring Security (`/admin/**` and `/api/admin/**` → `ADMIN`),
while customer actions require `CUSTOMER` and public catalog reads are open.

**API equivalents (optional):**

```http
GET /api/admin/orders                       # as CUSTOMER -> 403 Forbidden
GET /api/admin/orders                       # as ADMIN    -> 200 paged orders
```

---

## 2. (02:00–04:00) Search, browse & approved reviews

**Goal:** demonstrate catalog search/filter and the "only APPROVED reviews are
public" rule.

1. Browse `http://localhost:8080/products` — the public catalog.
   - **Expected:** 11 active products listed (the inactive *Leather Wallet* is
     excluded; the out-of-stock *Smart Watch Series 5* is still listed).
2. Search: `http://localhost:8080/products?keyword=wireless`
   - **Expected:** only *Wireless Mouse* matches.
3. Filter by category, e.g. `http://localhost:8080/products?categoryId=1`
   (Electronics) → 5 electronics products; try `inStock=false` to see the
   out-of-stock *Smart Watch Series 5*.
4. Open a product detail page, e.g. `http://localhost:8080/products/1`
   (*Wireless Mouse*).
   - **Expected:** image, price, stock state, category, and the approved review
     *"Superb tracking and a comfortable grip. Highly recommended."*
5. Contrast with a product whose only review is still **PENDING**:
   `http://localhost:8080/products/4` (*Noise-Cancelling Headphones*).
   - **Expected:** no published reviews shown (the pending review is hidden).

**API equivalents:**

```http
GET /api/products?page=0&size=10               # 200, active products only
GET /api/products/1/reviews                    # 200 -> 1 APPROVED review
GET /api/products/4/reviews                    # 200 -> 0 reviews (PENDING hidden)
```

**Talking points:** search/filter are server-side (`ProductSpecification`);
detail pages and `GET /api/products/{id}/reviews` only ever surface
`APPROVED` reviews — a `PENDING` review is invisible until an admin approves it.

---

## 3. (04:00–06:00) Cart — add/update with stock validation

**Goal:** add and update cart items, and show stock limits are enforced.

> Stay logged in as the CUSTOMER (`customer@demo.shop`) for this section.

1. Add *Wireless Mouse* (id `1`): `POST /api/cart/items`
   ```json
   {"productId": 1, "quantity": 2}
   ```
   - **Expected:** `200` `CartResponse` with one item, `quantity: 2`.
2. Add *Ceramic Coffee Mug* (id `9`): `{"productId": 9, "quantity": 3}` → `200`.
3. Update quantity: `PATCH /api/cart/items/{itemId}` `{"quantity": 5}` (the
   *Wireless Mouse* line) → `200`, quantity now `5`.
4. **Stock validation (rejected):** `POST /api/cart/items`
   `{"productId": 1, "quantity": 9999}`
   - **Expected:** `409 Conflict` — *"Requested quantity exceeds available stock"*.
5. **Out-of-stock (rejected):** `POST /api/cart/items`
   `{"productId": 5, "quantity": 1}` (*Smart Watch Series 5*, stock 0)
   - **Expected:** `409 Conflict` — *"Product is unavailable"*.

**Talking points:** the cart never reserves inventory; quantities are validated
against live stock, and the combined quantity can never exceed current stock.
(No mutation leaves the cart in a bad state.)

---

## 4. (06:00–08:00) Checkout — address selection, order creation, stock deduction

**Goal:** complete a checkout with a selected address and observe stock deduction.

1. Open `http://localhost:8080/checkout` (cart still has *Wireless Mouse* ×5 and
   *Ceramic Coffee Mug* ×3).
   - **Expected:** cart summary and the customer's two saved addresses, with
     *Home* marked default.
2. Choose *Home* (`deliveryAddressId = 1`) and submit.
   - **Expected:** redirect to `/orders/{newId}` with the new `PENDING` order,
     whose shipping section is a snapshot of the *Home* address.
3. Verify **stock deduction**:
   - `GET /api/products/1` → `stockQuantity` `20` (was `25`, −5).
   - `GET /api/products/9` → `stockQuantity` `97` (was `100`, −3).
4. Verify the **cart is cleared**: `GET /api/cart` → `{"cartId":…,"items":[],"subtotal":0}`.

**Talking points:** checkout is one `@Transactional` unit — it locks the
customer and product rows in ascending product-id order, re-validates stock and
price under the lock, snapshots the order + items + address, decrements stock,
and clears the purchased cart items. Any failure rolls the whole thing back.

---

## 5. (08:00–10:00) Order transition rule & cancellation

**Goal:** show the allowlisted status lifecycle (admin) and customer
cancellation with stock restoration.

1. **Admin advances seeded order #1** (`PENDING` → `CONFIRMED` → `SHIPPED` →
   `DELIVERED`). As ADMIN:
   ```http
   PATCH /api/admin/orders/1/status
   Content-Type: application/json
   X-CSRF-TOKEN: <token>

   {"status": "CONFIRMED", "expectedStatus": "PENDING"}   # -> 200 CONFIRMED
   {"status": "SHIPPED",   "expectedStatus": "CONFIRMED"} # -> 200 SHIPPED
   {"status": "DELIVERED", "expectedStatus": "SHIPPED"}   # -> 200 DELIVERED
   ```
   - **Expected:** each call returns the updated order detail; skipping a step
     (e.g. `PENDING` → `SHIPPED`) would return `409 INVALID_TRANSITION`.
2. **Customer cancels the new PENDING order** created in section 4. As CUSTOMER:
   ```http
   POST /api/orders/{newId}/cancel            # or POST /orders/{newId}/cancel (UI)
   ```
   - **Expected:** `204`/redirect; order status becomes `CANCELLED` and stock is
     **restored** (`Wireless Mouse` 20→25, `Ceramic Coffee Mug` 97→100).

**Talking points:** `OrderStatusTransitionPolicy` is the single allowlist —
`PENDING→{CONFIRMED,CANCELLED}`, `CONFIRMED→{SHIPPED,CANCELLED}`,
`SHIPPED→{DELIVERED}`, `DELIVERED`/`CANCELLED` terminal. Customer cancellation is
only legal while `PENDING`/`CONFIRMED` and restores stock transactionally.

---

## 6. (10:00–12:00) Review moderation (submit → approve)

**Goal:** a customer submits a review (`PENDING`), an admin approves it, and it
becomes publicly visible.

> The seeded fixture leaves *Spring Boot in Action* (id `8`) delivered but
> **unreviewed** by the demo customer — the intended live-review target.

1. As CUSTOMER, submit the review:
   ```http
   POST /api/products/8/reviews
   Content-Type: application/json
   X-CSRF-TOKEN: <token>

   {"rating": 5, "comment": "Excellent, practical guide - exactly what I needed."}
   ```
   - **Expected:** `201 Created`, `moderationStatus: "PENDING"`.
2. Confirm it is **not yet public**:
   `GET /api/products/8/reviews` → `reviews: []` (but the author sees their own
   pending review in `currentUserReview`).
3. As ADMIN, approve it:
   ```http
   PATCH /api/admin/reviews/{reviewId}/publish
   ```
   - **Expected:** `200`, `moderationStatus: "APPROVED"`.
4. Confirm it is now public: `GET /api/products/8/reviews` → 1 approved review,
   `summary.publishedReviewCount: 1`, `averageRating: 5.0`.

**Talking points:** one review per customer per product; writing requires a
`DELIVERED` order containing the product; admin `publish`/`hide` is the only way
to approve/reject, and moderation cannot move a review back to `PENDING`.

---

## 7. (12:00–14:00) Analytics & dashboards

**Goal:** both dashboards reflect the live data (including this demo's changes).

1. **Customer activity dashboard** (as CUSTOMER):
   `http://localhost:8080/dashboard` or `GET /api/dashboard`
   - **Expected:** recent orders, order-status counts, cart summary, default
     address (*Home*), review summary (submitted/approved/pending), and review
     opportunities (delivered-but-unreviewed products).
2. **Admin analytics** (as ADMIN): `http://localhost:8080/admin`
   - **Expected (fresh-reset baseline):** `customerCount: 2`, `orderCount: 6`,
     `productCount: 12`, `activeProductCount: 11`, `inactiveProductCount: 1`,
     `lowStockProductCount: 3`, `totalRevenue: 482.89` (cancelled excluded),
     and `ordersByStatus` showing all five statuses.
   - **Live delta:** after §4–§6 the demo has added one order (created, then
     cancelled) and one approved review, so `orderCount` shows `7` (one extra
     `CANCELLED`) and the customer's `approvedCount` shows `1` — revenue stays
     `482.89` because the cancelled order is excluded.

**Talking points:** the customer dashboard is strictly owner-scoped (every query
keyed on the signed-in customer id); the admin dashboard aggregates across the
marketplace and excludes cancelled orders from revenue.

---

## 8. (14:00–15:00) Rejected invalid operation

**Goal:** demonstrate a clean, structured rejection.

1. **Illegal terminal transition** (as ADMIN):
   ```http
   PATCH /api/admin/orders/4/status
   Content-Type: application/json
   X-CSRF-TOKEN: <token>

   {"status": "CONFIRMED", "expectedStatus": "DELIVERED"}
   ```
   - **Expected:** `409 Conflict` with structured `application/problem+json`:
     ```json
     {"title":"Invalid order transition","status":409,
      "code":"INVALID_TRANSITION","fromStatus":"DELIVERED","toStatus":"CONFIRMED"}
     ```
     (`DELIVERED` is terminal.)
2. **Customer hits an admin route** (as CUSTOMER): `GET /api/admin/orders`
   - **Expected:** `403 Forbidden` (structured `ProblemDetail`).
3. **Review without a purchase** (optional, as CUSTOMER): submit a review for a
   product the customer never had delivered → `409 Conflict`
   *"Only customers with a delivered order containing this product can write a review"*.

**Talking points:** errors are RFC 9457 `ProblemDetail` with `title`, `status`,
`detail`, and scenario-specific fields (`code`, `fromStatus`/`toStatus`,
`expectedStatus`/`currentStatus`); role violations are `403`; business-rule
violations are `409`.

---

## Wrap-up

- Reset again with `./scripts/reset-demo.sh` to confirm the whole flow is
  repeatable from a fresh clone.
- Cross-reference every scenario against
  [docs/demo-checklist.md](demo-checklist.md).
