# CAP-40 Requirement & Verification Checklist

Companion to [`docs/demo-script.md`](demo-script.md). Maps every demonstration
acceptance scenario — and the broader project requirements it exercises — to a
concrete route/endpoint, a demo step, and its automated test coverage, plus the
**fresh-clone rehearsal** procedure.

---

## 1. Demo acceptance scenarios

| # | Scenario | Concrete route / endpoint | Demo step | Automated coverage |
|---|---|---|---|---|
| 1a | CUSTOMER login | `POST /login` → `/home` | §1 | `FinalDemoFlowIntegrationTest` (`/api/auth/login` credential check) |
| 1b | ADMIN login | `POST /login` → `/home` | §1 | `FinalDemoFlowIntegrationTest` (`/api/auth/login`) |
| 1c | RBAC separation | `GET /admin`, `GET /api/admin/**` | §1, §8 | `demoSeed…`, `customerCannotAccessAdminApi`, `adminCanAccessAdminApi` |
| 2 | Search & browse | `GET /products`, `GET /products?keyword=`, `GET /api/products`, `GET /api/products/{id}` | §2 | `searchReturnsMatchingProducts`, `productDetailShowsApprovedReviews` |
| 2 | Approved reviews visible | `GET /api/products/{id}/reviews` | §2 | `productDetailShowsApprovedReviews` |
| 3 | Cart add/update + stock validation | `POST /api/cart/items`, `PATCH /api/cart/items/{id}` | §3 | `cartAddUpdateAndStockValidation` |
| 4 | Checkout + stock deduction | `POST /checkout` (→ `/orders/{id}`) | §4 | `checkoutCreatesOrderAndDeductsStock` |
| 5a | Legal status transition | `PATCH /api/admin/orders/{id}/status` | §5 | `invalidOrderTransitionRejected` (policy), `AdminOrderStatusControllerTest` |
| 5b | Customer cancellation + stock restore | `POST /api/orders/{id}/cancel` | §5 | `customerCancellationRestoresStock` |
| 6 | Review moderation (PENDING→APPROVED) | `POST /api/products/{id}/reviews`, `PATCH /api/admin/reviews/{id}/publish` | §6 | `reviewModerationFlow` |
| 7 | Customer dashboard | `GET /dashboard`, `GET /api/dashboard` | §7 | `analyticsAndDashboardsReflectData` |
| 7 | Admin analytics | `GET /admin` | §7 | `analyticsAndDashboardsReflectData` |
| 8 | Rejected invalid operation | `PATCH /api/admin/orders/{id}/status` (terminal), `GET /api/admin/orders` (wrong role), `POST /api/products/{id}/reviews` (unpurchased) | §8 | `invalidOrderTransitionRejected`, `customerCannotAccessAdminApi` |

---

## 2. Project / epic requirement → coverage matrix

| Requirement (capability) | Route / endpoint | Demo | Automated test(s) |
|---|---|---|---|
| Deterministic demo seed (roles, catalog, orders, reviews) | `demo` profile `DemoDataInitializer` | §0 | `FinalDemoFlowIntegrationTest.demoSeed_producesDeterministicFixture` |
| Repeatable reset | `scripts/reset-demo.*`, `demo` profile | §0 | — (procedure) |
| Registration assigns CUSTOMER only | `POST /api/auth/register`, `POST /register` | — | `AuthApiContractTest` |
| Two roles only (no SELLER) | `mn.icode.model.Role` | §1 | `AuthApiContractTest`, `AdminProductApiSecurityTest` |
| Session form login / CSRF | `POST /login`, `POST /logout` | §1 | `AuthApiContractTest`, `UiAssetsTest` |
| Catalog list / detail (active only) | `GET /api/products`, `GET /api/products/{id}` | §2 | `ProductApiControllerTest`, `ProductPageControllerTest` |
| Search & filter | `GET /products` (keyword/category/price/stock/sort) | §2 | `CustomerBrowseIntegrationTest`, `ProductServiceTest` |
| Product detail + approved reviews | `GET /products/{id}`, `GET /api/products/{id}/reviews` | §2 | `ReviewApiIntegrationTest` |
| Cart add / update / delete + stock validation | `/api/cart/**` | §3 | `CartServiceTest`, `CartApiControllerTest`, `FinalDemoFlowIntegrationTest.cartAddUpdateAndStockValidation` |
| Checkout transaction (locks, snapshots, stock, cart clear) | `POST /checkout` | §4 | `CheckoutServiceIntegrationTest`, `FinalDemoFlowIntegrationTest.checkoutCreatesOrderAndDeductsStock` |
| Oversell prevention / concurrent checkout | `CheckoutService` | §4 | `CheckoutServiceIntegrationTest` (concurrency) |
| Order history / detail (owner-scoped) | `GET /orders`, `GET /api/orders`, `GET /orders/{id}` | §5 | `OrderApiControllerTest`, `OrderPageControllerTest`, `OrderServiceTest` |
| Admin order list / filter / detail | `GET /api/admin/orders` | §1, §7 | `AdminOrderServiceTest`, `AdminOrderSearchIntegrationTest` |
| Order status transition allowlist | `PATCH /api/admin/orders/{id}/status` | §5, §8 | `AdminOrderStatusServiceTest`, `AdminOrderStatusControllerTest`, `OrderStatusTransitionPolicyTest` |
| Customer cancellation + stock restore | `POST /api/orders/{id}/cancel` | §5 | `OrderCancellationIntegrationTest`, `FinalDemoFlowIntegrationTest.customerCancellationRestoresStock` |
| Review create/edit/delete (ownership, eligibility, duplicate) | `POST/PUT/DELETE /api/products/{id}/reviews`, `/api/reviews/{id}` | §6 | `ReviewApiIntegrationTest`, `CustomerReviewServiceTest`, `ReviewServiceTest` |
| Review moderation (publish/hide) | `PATCH /api/admin/reviews/{id}/publish`, `/hide` | §6 | `AdminReviewApiContractTest`, `FinalDemoFlowIntegrationTest.reviewModerationFlow` |
| Customer dashboard (owner-scoped) | `GET /dashboard`, `GET /api/dashboard` | §7 | `DashboardServiceTest`, `DashboardIntegrationTest` |
| Admin analytics | `GET /admin` | §7 | `AdminAnalyticsServiceTest` |
| Addresses CRUD | `/addresses`, `/api/addresses` | §4 | `AddressApiControllerTest`, `AddressWebControllerTest` |
| Profile | `/profile`, `/api/profile` | — | `UserProfileServiceTest`, `ProfileControllerTest` |
| Structured errors (`ProblemDetail`, 400/403/404/409) | `GlobalExceptionHandler` | §8 | `GlobalExceptionHandlerTest`, `AdminOrderStatusControllerTest` |
| Admin user enable/disable | `PATCH /api/admin/users/{id}/enabled` | — | `AdminUserIntegrationTest` |

---

## 3. Fresh-clone rehearsal (verify before the demo)

Run through these from a **brand-new clone** to prove the package is fully
self-contained and repeatable:

1. **Clone & prerequisites**
   ```bash
   git clone <repository-url> nippon_spring_2026_ecommerce_project
   cd nippon_spring_2026_ecommerce_project
   ```
   Confirm JDK 25 and PostgreSQL (or Docker) are available.

2. **Start PostgreSQL** (two databases — `ecommerce` and `ecommerce_test`):
   ```bash
   docker compose up -d
   # or, without Docker:
   #   createdb -U postgres ecommerce
   #   createdb -U postgres ecommerce_test
   ```

3. **Full test suite passes** (this also exercises the demo seed + flow test):
   ```bash
   ./mvnw test
   ```
   - Expect `BUILD SUCCESS`, `0 failures / 0 errors`, and **zero `mn.ice`
     references** anywhere in the output.

4. **Reset + seed + run** (one command):
   ```bash
   ./scripts/reset-demo.sh          # .\scripts\reset-demo.ps1 on Windows
   ```
   - Wait for `Demo data seeded (profile 'demo').`

5. **Rehearse the script** end-to-end using
   [`docs/demo-script.md`](demo-script.md) — all 8 sections in ~15 minutes.

6. **Reset again** (`Ctrl+C`, then `./scripts/reset-demo.sh`) to confirm the
   demo is reproducible, then walk the 8 acceptance scenarios in
   [§1](#1-demo-acceptance-scenarios) once more.

7. **Sanity checks after reset**:
   ```sql
   -- applied migrations
   SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;
   -- seeded users
   SELECT email, role, enabled FROM users ORDER BY id;
   ```
   - Expect migrations `3..8`, and `admin@demo.shop` (ADMIN),
     `customer@demo.shop` (CUSTOMER), `reviewer@demo.shop` (CUSTOMER).
