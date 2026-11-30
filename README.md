# nippon_spring_2026_ecommerce_project

A Spring Boot e-commerce web application (Java 25, Spring Boot 4, Thymeleaf, Flyway,
PostgreSQL) built by an issue-driven team across many CAP issues. This README is the
single source of truth for a **fresh-clone evaluator**: clone the repository, start
PostgreSQL, run the app and tests, and log in — following only this file.

- **HTTP API reference** (request/response examples and the verified contract):
  [`docs/api.md`](docs/api.md)
- **Final entity-relationship diagram** (Mermaid + full table reference):
  [`docs/erd.md`](docs/erd.md)
- **Repeatable final demonstration** (timed script + requirement checklist):
  [`docs/demo-script.md`](docs/demo-script.md) · [`docs/demo-checklist.md`](docs/demo-checklist.md)
- **Contributing / branch workflow**: [`CONTRIBUTING.md`](CONTRIBUTING.md)

---

## Table of contents

1. [Prerequisites](#prerequisites)
2. [Quick start](#quick-start)
3. [Environment & configuration](#environment--configuration)
4. [Docker & application startup](#docker--application-startup)
5. [Database migrations (Flyway)](#database-migrations-flyway)
6. [Running tests](#running-tests)
7. [Accounts & first login](#accounts--first-login)
8. [Demo data & final demonstration (CAP-40)](#demo-data--final-demonstration-cap-40)
9. [System architecture](#system-architecture)
10. [Core business rules](#core-business-rules)
11. [API & route overview](#api--route-overview)
12. [Known limitations & out of scope](#known-limitations--out-of-scope)
13. [Detailed feature reference](#detailed-feature-reference)

---

## Prerequisites

| Requirement | Version / notes |
|---|---|
| **Java** | **25** (JDK 25). `pom.xml` sets `java.version=25`; Temurin 25 is used in CI (`actions/setup-java`, `temurin`, `25`). |
| **Maven** | Not required globally — the Maven wrapper `./mvnw` (Unix) / `.\mvnw.cmd` (Windows) downloads Apache Maven 3.9.11 on first use. |
| **PostgreSQL** | Any recent version works. CI uses the `postgres:16` Docker image; the repository has been verified against PostgreSQL 18. |
| **Docker / Docker Compose** | *Optional* — only needed if you run PostgreSQL in a container rather than using a local installation. |

Two PostgreSQL databases are used:

- `ecommerce` — the running application (default profile).
- `ecommerce_test` — the `postgres-test` integration-test profile.

Both use the superuser `postgres` with password `postgres` by default (see
[Environment & configuration](#environment--configuration)).

---

## Quick start

```bash
# 1. Clone and enter the repository
git clone <repository-url> nippon_spring_2026_ecommerce_project
cd nippon_spring_2026_ecommerce_project

# 2. Start PostgreSQL with the two required databases (see the Docker section
#    below, or use an existing local PostgreSQL and create the databases manually):
docker compose up -d
#    …or, without Docker:
#    createdb -U postgres ecommerce
#    createdb -U postgres ecommerce_test

# 3. Run the application (Flyway migrates the schema automatically on startup)
./mvnw spring-boot:run

# 4. In another terminal, run the full test suite
./mvnw test
```

Then open http://localhost:8080 in a browser. Register an account at
`/register`, or promote an account to `ADMIN` as described in
[Accounts & first login](#accounts--first-login).

---

## Environment & configuration

Configuration lives in `src/main/resources/application.properties` with two
Spring-profile overrides. The application is **not** parameterised by many
environment variables by default — the default profile uses hard-coded local
development values (below). You can override any Spring Boot property at runtime
using Spring's relaxed-binding environment variables (for example
`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`,
`SPRING_DATASOURCE_PASSWORD`, `SERVER_PORT`) or JVM args
(`--spring.datasource.url=…`).

### Default profile (`application.properties`)

| Property | Value | Meaning |
|---|---|---|
| `spring.datasource.url` | `jdbc:postgresql://localhost:5432/ecommerce` | App database |
| `spring.datasource.username` | `postgres` | DB user |
| `spring.datasource.password` | `postgres` | DB password |
| `spring.datasource.driver-class-name` | `org.postgresql.Driver` | Driver |
| `spring.jpa.hibernate.ddl-auto` | `update` | Hibernate updates schema (Flyway is the source of truth) |
| `spring.jpa.show-sql` | `true` | Log SQL (development) |
| `spring.thymeleaf.cache` | `false` | Disable template cache (development) |
| `spring.devtools.restart.enabled` | `true` | Devtools restart |
| `server.port` | `8080` | HTTP port |
| `mn.icode.cart.max-quantity` | `99` | Defined but currently **unused** (cart quantities are bounded by live stock in `CartService`) |

> The default profile does **not** read `DB_URL` / `DB_USERNAME` / `DB_PASSWORD`
> environment variables (those lines are commented out). Use Spring's standard
> relaxed-binding env vars (`SPRING_DATASOURCE_*`) or edit the file to change them.

### `test` profile (`application-test.properties`)

Used by many unit/web tests via `@ActiveProfiles("test")`:

- `spring.datasource.url=jdbc:h2:mem:testdb` (H2 in-memory)
- `spring.flyway.enabled=false` — schema is created by Hibernate (`ddl-auto=update`)
- `spring.jpa.show-sql=false`

### `postgres-test` profile (`src/test/resources/application-postgres-test.properties`)

Used by the PostgreSQL integration tests via `@ActiveProfiles("postgres-test")`:

| Property | Value |
|---|---|
| `spring.datasource.url` | `${DB_URL:jdbc:postgresql://localhost:5432/ecommerce_test}` |
| `spring.datasource.username` | `${TEST_DB_USERNAME:postgres}` |
| `spring.datasource.password` | `${TEST_DB_PASSWORD:postgres}` |
| `spring.flyway.enabled` | `true` |
| `spring.jpa.hibernate.ddl-auto` | `validate` |

The environment variables `DB_URL`, `TEST_DB_USERNAME` and `TEST_DB_PASSWORD` **are**
honoured by this profile (CI sets them — see `.github/workflows/ci.yml`).

---

## Docker & application startup

### Option A — Docker Compose (recommended for a fresh clone)

A [`docker-compose.yml`](docker-compose.yml) at the repository root runs
`postgres:16` and, on first start, creates both `ecommerce` and `ecommerce_test`.

```bash
docker compose up -d            # start PostgreSQL (port 5432)
docker compose ps               # verify it is healthy
docker compose down             # stop (add -v to also delete the volume/data)
```

### Option B — Local PostgreSQL

If you already have PostgreSQL running, just create the two databases:

```sql
CREATE DATABASE ecommerce;
CREATE DATABASE ecommerce_test;
```

The default credentials (`postgres` / `postgres`) must match
`application.properties`, or override them as described above.

### Boot the application

```bash
./mvnw spring-boot:run
```

Flyway applies all migrations automatically before the app serves requests. Local URLs:

- App home / landing page: **http://localhost:8080/**
- Product catalog: **http://localhost:8080/products**
- Login: **http://localhost:8080/login**
- Registration: **http://localhost:8080/register**

---

## Database migrations (Flyway)

Schema changes are versioned SQL migrations in
`src/main/resources/db/migration`:

| Version | File | What it creates |
|---|---|---|
| `V3` | `V3__create_users_and_addresses.sql` | `users`, `address` |
| `V4` | `V4__create_catalog_tables.sql` | `category`, `product`, `product_image` |
| `V5` | `V5__create_cart_and_cart_items.sql` | `cart`, `cart_items` |
| `V6` | `V6__create_orders.sql` | `orders`, `order_items` |
| `V7` | `V7__create_reviews.sql` | `reviews` |
| `V8` | `V8__add_updated_at_to_product.sql` | adds `product.updated_at` |

- Flyway runs automatically on application startup (default and `postgres-test`
  profiles; disabled only in the H2 `test` profile where Hibernate creates the
  schema instead).
- There is intentionally no `V1` or `V2`; Flyway starts at version 3 and applies
  3→8 in order. Applied history is recorded in the `flyway_schema_history` table.
- **There are no seed/`INSERT` migrations and no `CommandLineRunner`/data-seeder
  bean.** Migrations create schema only; the database starts empty (see
  [Accounts & first login](#accounts--first-login)).

Verify migrations applied:

```sql
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;
-- expect versions 3..8, success = t
```

The full resulting schema is documented in [`docs/erd.md`](docs/erd.md).

---

## Running tests

```bash
./mvnw test            # full suite (unit + web + PostgreSQL integration tests)
./mvnw test-compile    # compile only, no test execution
./mvnw verify          # what CI runs (see .github/workflows/ci.yml)
```

To run a single test class:

```bash
./mvnw -Dtest=CheckoutServiceIntegrationTest test
```

**Database prerequisite:** the `postgres-test` profile tests
(`CartApiControllerTest`, `CheckoutServiceIntegrationTest`,
`OrderCancellationIntegrationTest`, `ProductImageServiceIntegrationTest`, and
others) connect to `jdbc:postgresql://localhost:5432/ecommerce_test` by default.
That database (and a running PostgreSQL server with the default credentials) must
exist for `./mvnw test` to pass end-to-end. The `test`-profile and MockMvc tests use
in-memory H2 and need no database.

The suite currently contains **475 tests** with **0 failures / 0 errors** (verified).

---

## Accounts & first login

> **Demo shortcut:** the opt-in `demo` profile seeds a ready-to-use ADMIN and
> CUSTOMER (plus a second customer) with known credentials — see
> [Demo data & final demonstration (CAP-40)](#demo-data--final-demonstration-cap-40).
> The rest of this section describes the **default** profile.

**In the default profile the system ships with no pre-seeded accounts.** There
are no `INSERT` statements in the migrations and no
data-seeder/`CommandLineRunner` component, so a fresh database contains zero
users. Registration always creates a **CUSTOMER** account
(`UserService.registerUser` forces `role = CUSTOMER`).

### Register a customer

Via the UI at **http://localhost:8080/register**, or:

```http
POST /api/auth/register
Content-Type: application/json

{"firstName":"Nora","lastName":"Test","email":"nora@example.com","password":"secret","phone":"99112233"}
```

`firstName`/`lastName` are required (≤ 100 chars), `email` must be valid and
unique (case-insensitively normalised to lower case), `password` is required, and
`phone` is optional. Passwords are stored as BCrypt hashes.

### Create the first ADMIN

There is no self-service role change and no admin bootstrap. To obtain an `ADMIN`
account, register a customer and then promote it directly in the database:

```sql
UPDATE users SET role = 'ADMIN' WHERE email = 'nora@example.com';
```

Then log in through the normal form at `/login` with that email and password to
access `/admin` and the `/api/admin/**` endpoints. (`ADMIN` and `CUSTOMER` are the
only two roles — see `mn.icode.model.Role`.)

> Because the schema is empty on first start, also create **categories and products**
> through the admin UI (`/admin/categories`, `/admin/products`) before testing
> checkout, cart, and reviews.

---

## Demo data & final demonstration (CAP-40)

A repeatable final demonstration is delivered as an **opt-in `demo` Spring
profile**. It is completely isolated from the default profile and every existing
test: activating `demo` is the only way the seeder (`mn.icode.demo`) runs.

### One-command reset & launch

```bash
# Docker (recommended): wipes the databases, re-runs Flyway, and seeds demo data
./scripts/reset-demo.sh              # .\scripts\reset-demo.ps1 on Windows

# ...or, without Docker (local PostgreSQL):
psql -U postgres -c "DROP DATABASE IF EXISTS ecommerce; CREATE DATABASE ecommerce;"
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

The `demo` profile wipes every business table and re-inserts a **deterministic**
fixture on every startup, so the demo is identical each run. Wait for the log
line `Demo data seeded (profile 'demo').`, then open http://localhost:8080.

### Seeded demo credentials

| Role | Email (login) | Password |
|---|---|---|
| ADMIN | `admin@demo.shop` | `DemoAdmin123!` |
| CUSTOMER | `customer@demo.shop` | `DemoCustomer123!` |
| CUSTOMER | `reviewer@demo.shop` | `DemoReviewer123!` |

The fixture also includes: 4 categories, 12 products (varied stock/prices and
searchable names, including one inactive and one out-of-stock product), orders in
**every** lifecycle state (`PENDING`, `CONFIRMED`, `SHIPPED`, `DELIVERED`,
`CANCELLED`), and reviews in `PENDING` and `APPROVED` states — plus a delivered
product intentionally left **unreviewed** for the live moderation step.

### Demonstration guide, checklist & rehearsal

- **Timed, minute-by-minute walkthrough** (both roles, search, cart, checkout,
  transition/cancellation, moderation, dashboards, and a rejected invalid
  operation): [`docs/demo-script.md`](docs/demo-script.md).
- **Requirement verification checklist** and **fresh-clone rehearsal** steps:
  [`docs/demo-checklist.md`](docs/demo-checklist.md).
- **Automated verification** of the whole demo flow:
  `mn.icode.demo.FinalDemoFlowIntegrationTest` (runs under `./mvnw test`).

The demo profile is **opt-in only**: `./mvnw test` and a normal
`./mvnw spring-boot:run` (no profile) behave exactly as before.

---

## System architecture

### Tech stack

- **Java 25**, **Spring Boot 4.1.1** (`spring-boot-starter-parent`)
- **Spring MVC** (`spring-boot-starter-webmvc`) + **Thymeleaf** server-rendered UI
- **Spring Data JPA** (`spring-boot-starter-data-jpa`) with Hibernate
- **Spring Security** (`spring-boot-starter-security`, `spring-security-crypto`,
  `spring-security-test`) — form login, session, CSRF, role-based access
- **Flyway** (`spring-boot-starter-flyway`, `flyway-database-postgresql`) for schema
- **PostgreSQL** (`postgresql`) in runtime; **H2** for the `test` profile
- **Bean Validation** (`spring-boot-starter-validation`)

### Package structure (`mn.icode.*`)

| Package | Responsibility |
|---|---|
| `mn.icode` | Application entry point (`SpringBootEcommerceApplication`) |
| `mn.icode.controller` | REST `@RestController`s (public, customer, and admin APIs) |
| `mn.icode.web` | Server-rendered `@Controller`s + shared nav model (`NavModel`, `NavModelAdvice`) |
| `mn.icode.service` | Business logic / transaction boundaries (checkout, cart, orders, reviews, analytics, …) |
| `mn.icode.repository` | Spring Data JPA repositories |
| `mn.icode.entity` | JPA entities mapped to the Flyway schema |
| `mn.icode.dto` | Request/response DTOs |
| `mn.icode.model` | Domain enums/policies (`Role`, `OrderStatus`, `ReviewStatus`, `OrderStatusTransitionPolicy`) |
| `mn.icode.exception` | Custom exceptions + `GlobalExceptionHandler` (`ProblemDetail`) |
| `mn.icode.config` | `SecurityConfig`, `EnabledSessionFilter` |
| `mn.icode.specification` | JPA specifications for product filtering |

### Layered architecture

```
Thymeleaf templates (server-rendered UI)
        │  + static/js JSON clients (fetch + CSRF header)
        ▼
Controllers (mn.icode.controller REST  +  mn.icode.web MVC)
        ▼
Services (mn.icode.service — @Transactional, pessimistic locks)
        ▼
Repositories (mn.icode.repository — Spring Data JPA)
        ▼
PostgreSQL (schema managed by Flyway migrations)
```

Cross-cutting concerns: Spring Security (authentication, RBAC, CSRF), bean
validation, and a global exception handler that returns RFC 9457 `ProblemDetail`
for API errors and rendered `error/403`, `error/404`, `error/500` pages for browser
requests.

---

## Core business rules

### Authentication & RBAC

- Session-backed form login (`POST /login`, username = email). Success → `/home`,
  failure → `/login?error`. Logout is `POST /logout` (CSRF-protected).
- Two roles only: `CUSTOMER` and `ADMIN`. No `SELLER`.
- `/admin/**` and `/api/admin/**` require `ADMIN`; customer actions require
  `CUSTOMER`; public catalog reads are `permitAll`. `anyRequest().authenticated()`
  covers everything else.
- Disabled accounts cannot log in, and an `EnabledSessionFilter` invalidates the
  session of a user whose account is disabled (see CAP-33).
- A separate `/api/auth/**` API (`register`, `login`, `logout`, `status`) is
  CSRF-exempt and per-request only — `login`/`logout` there do **not** create or
  destroy the browser session.
- Mutations outside `/api/auth/**` require a valid Spring Security CSRF token
  (Thymeleaf injects it into `th:action` forms; JSON clients read it from the
  `_csrf` / `_csrf_header` meta tags and send `X-CSRF-TOKEN`).

### Cart / checkout stock locking & rollback

- A cart does **not** reserve inventory. Quantities are validated against live
  stock; unavailable/inactive products remain visible in the cart.
- Checkout (`CheckoutService.checkout`) is one `@Transactional` unit: it locks the
  customer row and product rows **in ascending product-id order**, re-validates
  stock/price/ownership under lock, decrements stock, snapshots the order +
  order items + delivery address, clears the purchased cart items, and commits.
- Any failure rolls back the whole transaction: no partial order, stock restored,
  cart intact. Two customers cannot oversell the last unit (covered by PostgreSQL
  integration tests, CAP-25/CAP-30).

### Order status transitions (allowlist)

`mn.icode.model.OrderStatusTransitionPolicy` is the single allowlist:

| Current | Allowed next |
|---|---|
| `PENDING` | `CONFIRMED`, `CANCELLED` |
| `CONFIRMED` | `SHIPPED`, `CANCELLED` |
| `SHIPPED` | `DELIVERED` |
| `DELIVERED` | *(terminal)* |
| `CANCELLED` | *(terminal)* |

Same-status, backward, skipped, and terminal transitions are rejected (`409`
`INVALID_TRANSITION`). Admin status updates require the `expectedStatus` the caller
saw, so stale concurrent updates return `409` `STALE_UPDATE`. Customer cancellation
(`PENDING`/`CONFIRMED`) restores stock transactionally; `SHIPPED`/`DELIVERED`/
`CANCELLED` are not cancellable.

### Reviews, moderation & eligibility

- Only `moderationStatus = APPROVED` reviews are publicly listed or counted.
- Create/edit resets a review to `PENDING`; one review per customer per product
  (DB unique `uq_review_customer_product` + service check).
- A customer may review a product only if they have a `DELIVERED` order containing
  it (CAP-26); otherwise `409`.
- Rating 1–5 and a non-blank comment ≤ 1000 chars; ownership enforced on
  update/delete. Admin moderation (`publish`/`hide`) is the only way to approve or
  reject, and cannot move a review back to `PENDING`.

### Admin analytics & customer dashboard scoping

- `/admin` (CAP-35) shows aggregate analytics: customer/order/product counts,
  active/inactive/low-stock products, revenue excluding cancelled orders, order
  counts by status, and recent orders/reviews.
- `/dashboard` and `/api/dashboard` (customer) aggregate the authenticated
  customer's own orders, cart, default address, review summary and review
  opportunities — every query is strictly keyed on the signed-in customer id.

---

## API & route overview

The complete request/response contract is in [`docs/api.md`](docs/api.md). Summary:

### Public

| Method | Route | Notes |
|---|---|---|
| GET | `/`, `/home`, `/products`, `/products/{id}`, `/login`, `/register` | Server-rendered pages |
| GET | `/api/products`, `/api/products/{id}` | Active products only, paged |
| GET | `/api/products/{productId}/reviews` | Published (approved) reviews + summary |
| POST | `/api/auth/register`, `/api/auth/login`, `/api/auth/logout` | CSRF-exempt, per-request |
| GET | `/api/auth/status` | Liveness text |

### Customer (role `CUSTOMER`)

| Method | Route | Notes |
|---|---|---|
| GET | `/dashboard`, `/api/dashboard` | Owner-scoped activity summary |
| GET/POST | `/cart`, `/checkout` | Cart page; checkout form (POST → `/orders/{id}`) |
| GET | `/api/cart` | Current cart |
| POST/PATCH/DELETE | `/api/cart/items`, `/api/cart/items/{itemId}` | Add / change quantity / remove |
| GET | `/orders`, `/orders/{id}`, `/api/orders`, `/api/orders/{id}` | Own order history/detail |
| POST | `/orders/{id}/cancel`, `/api/orders/{id}/cancel` | Cancel eligible order |
| GET/POST/PUT/DELETE | `/addresses`* and `/api/addresses`* | Own delivery addresses |
| GET/PUT | `/profile`, `/api/profile` | Own profile |
| POST/PUT/DELETE | `/api/products/{productId}/reviews`, `/api/reviews/{reviewId}` | Own reviews |

> `/addresses` and `/profile` (and their `/api/**` equivalents) are covered by the
> `anyRequest().authenticated()` rule — they require an authenticated session but are
> not role-gated; the remaining customer routes above explicitly require `CUSTOMER`.

### Admin (role `ADMIN`)

| Method | Route | Notes |
|---|---|---|
| GET | `/admin`, `/admin/categories`, `/admin/products`, `/admin/orders`, `/admin/users`, `/admin/reviews` | Dashboard + management pages |
| * | `/api/admin/categories`, `/api/admin/products`, `/api/admin/products/{id}/images`, `/api/admin/orders`, `/api/admin/orders/{id}/status`, `/api/admin/users`, `/api/admin/users/{id}/enabled`, `/api/admin/reviews`, `/api/admin/reviews/{id}/publish`, `/api/admin/reviews/{id}/hide` | JSON management APIs |

### Errors, CSRF & response format

- Controller-handled API errors use Spring `ProblemDetail`
  (`application/problem+json`) with `title`, `status`, `detail`, and optional
  extra properties (`errors`, `code`, `fromStatus`/`toStatus`,
  `expectedStatus`/`currentStatus`). See `mn.icode.exception.GlobalExceptionHandler`.
- Common codes: `400` validation / invalid request, `403` forbidden (role/CSRF),
  `404` resource not found, `409` conflict, `500` internal server error.
- Browser (`Accept: text/html`) requests for 404/500 render `templates/error/*.html`;
  anonymous protected requests redirect `302` to `/login`.

---

## Known limitations & out of scope

- **No `SELLER` role** — only `CUSTOMER` and `ADMIN` exist (deliberate; see
  CONTRIBUTING.md).
- **No payment, tax, shipping-rate, or delivery-fee integrations.** Checkout uses
  server-computed `subtotal == total`; no external billing.
- **No file/image upload or cloud storage.** Product images are URLs only.
- **No email delivery or verification, no password reset/forgot-password flow.**
- **Single delivery address per order** — checkout snapshots one owned address.
- **No self-service role management** — the first admin must be promoted via SQL
  (in the default profile; the opt-in `demo` profile seeds an admin directly).
- **No seed/demo data in the default profile** — a fresh database is empty
  (categories/products/accounts must be created manually). An opt-in `demo`
  profile seeds a deterministic fixture — see
  [Demo data & final demonstration (CAP-40)](#demo-data--final-demonstration-cap-40).
- **`spring.jpa.hibernate.ddl-auto=update`** in the default profile: Flyway owns the
  schema, but Hibernate is not set to `validate` locally.
- **Page responses serialise Spring Data `PageImpl` directly** (Spring warns this is
  not a stable long-term JSON contract).
- `order_items.product_id` is a denormalised snapshot, not a foreign key (see the
  ERD), so deleting a product does not cascade to order history.

---

## Detailed feature reference

The remainder of this document preserves the per-CAP implementation notes written by
the team. They are kept for reference; the authoritative guides are the sections
above, [`docs/api.md`](docs/api.md), and [`docs/erd.md`](docs/erd.md).

### Web UI routes (Thymeleaf)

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
| `/orders/{id}` | GET | Authenticated | `order-detail` | Customer order detail with snapshots |
| `/dashboard` | GET | `CUSTOMER` only | `dashboard` | Account overview: recent orders, order status counts, cart summary, default address, review summary and review opportunities |
| `/checkout` | GET / POST | `CUSTOMER` only | `checkout` / redirect | Review cart and choose owned address; POST creates order and redirects to `/orders/{id}` |
| `/addresses` | GET / POST | Authenticated | `addresses` | Manage own delivery addresses |
| `/profile` | GET / POST | Authenticated | `profile` | View/edit own profile |
| `/admin` | GET | `ADMIN` only | `admin/dashboard` | Stats cards and users table; empty state when no users |
| `/admin/categories` | GET | `ADMIN` only | `admin/categories` | JavaScript-driven category management page |
| `/admin/products` | GET | `ADMIN` only | `admin/products` | JavaScript-driven product management page |
| `/admin/orders` | GET | `ADMIN` only | `admin/orders` | Filtered, paginated orders by customer email, status and UTC date range |
| `/admin/orders/{id}` | GET | `ADMIN` only | `admin/order-detail` | Customer, shipping and item snapshots, totals and current status |
| `/admin/users` | GET | `ADMIN` only | `admin/users` | Searchable, paginated user list |
| `/admin/users/{id}` | GET | `ADMIN` only | `admin/user-detail` | Account detail and enable/disable action |
| `/admin/reviews` | GET | `ADMIN` only | `admin/reviews` | Review moderation list |
| `/admin/reviews/{id}` | GET | `ADMIN` only | `admin/review-detail` | Review moderation detail |
| `/logout` | POST | Authenticated | — | Form in the navigation; redirects to `/login?logout` |

Navigation differs by audience: anonymous users see *Sign in* / *Register*; authenticated customers additionally see *Shop*, *Products*, *My orders*, their email, and *Sign out*; admins get a single *Admin* link in the header plus a dedicated sidebar (`templates/fragments/admin-sidebar.html`) with *Dashboard*, *Products*, *Categories*, *Orders*, *Users*, *Reviews*, and *Back to shop*. Mutating requests require a CSRF token (Thymeleaf adds it automatically to `th:action` forms such as login, register, and sign out); `/api/auth/**` is CSRF-exempt; `/api/admin/**` requires both the `ADMIN` role and a valid CSRF token for mutations.

### Admin category API

The category page is a JavaScript client (`static/js/admin-categories.js`). It loads and mutates categories through the JSON API below, reading the CSRF token from the layout's `<meta name="_csrf">` and `<meta name="_csrf_header">` tags and sending it as the `X-CSRF-TOKEN` header on every POST/PUT/DELETE.

| Route | Method | Success | Errors |
|---|---|---|---|
| `/api/admin/categories` | GET | `200`, JSON array `{"id", "name"}` sorted by name | `302` → `/login` (anonymous), `403` (`CUSTOMER`) |
| `/api/admin/categories` | POST | `201`, created `{"id", "name"}` | `400` invalid name, `409` duplicate name, `403` missing CSRF token or wrong role |
| `/api/admin/categories/{id}` | PUT | `200`, updated `{"id", "name"}` | `400` invalid name, `404` unknown id, `409` duplicate name |
| `/api/admin/categories/{id}` | DELETE | `204` no content | `404` unknown id, `409` category still referenced by products |

### Category management rules

- Category names are required, trimmed, and limited to 150 characters.
- Duplicate names are rejected case-insensitively with `409`.
- The page and API require `ADMIN`; `CUSTOMER` gets `403`.
- Mutations must carry the CSRF token in the `X-CSRF-TOKEN` header.
- Deleting is safe: a category referenced by products returns `409`; unreferenced categories are deleted (`204`).

### Admin product management

The page at `/admin/products` uses `static/js/admin-products.js` and the protected JSON API below, reading the CSRF token from the layout meta tags and sending it as `X-CSRF-TOKEN`.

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

### Admin users (CAP-33)

The ADMIN-only pages `/admin/users` and `/admin/users/{id}` provide search, pagination, account detail, and enable/disable actions. The API returns only `id`, `firstName`, `lastName`, `email`, `role`, `enabled`, and `createdAt` (never passwords or addresses).

| Route | Method | Success | Errors |
|---|---|---|---|
| `/api/admin/users` | GET | `200`, paged user DTOs | `400` invalid page/size/query; `403` CUSTOMER |
| `/api/admin/users/{id}` | GET | `200`, user DTO | `404` unknown ID; `403` CUSTOMER |
| `/api/admin/users/{id}/enabled` | PATCH | `200`, updated user DTO | `400` missing/invalid `enabled`; `403` CUSTOMER or missing CSRF; `404` unknown ID; `409` self-disable or last enabled admin |

`GET /api/admin/users?query=example&page=0&size=20` searches case-insensitive substrings of first name, last name, and email. `page` is zero-based (default `0`); `size` defaults to `20` and must be 1–100. Results are ordered by `createdAt DESC, id DESC`. PATCH accepts only `{"enabled":false}` or `{"enabled":true}`. Role changes are not supported. Disabling the current admin or the final enabled admin is refused; concurrent admin disables serialize on locked admin rows.

### Admin orders (CAP-28)

| Route | Method | Success | Errors |
|---|---|---|---|
| `/api/admin/orders` | GET | `200`, paged `content` with `id`, `createdAt`, `status`, `customerEmail`, `total` and page metadata | `400` invalid range/page/size, `403` CUSTOMER |
| `/api/admin/orders/{id}` | GET | `200`, customer name/email, shipping address and item snapshots, subtotal, total and current status | `404` unknown order, `403` CUSTOMER |
| `/api/admin/orders/{id}/status` | PATCH | `200`, updated order detail | `400` invalid/missing fields, `403` CUSTOMER or missing/invalid CSRF, `404` unknown order, `409` invalid transition or stale update |

Optional list parameters: `email` (exact match, trimmed and case-insensitive), `status` (`PENDING`, `CONFIRMED`, `SHIPPED`, `DELIVERED`, `CANCELLED`), `from` and `to` (`yyyy-MM-dd`, inclusive UTC days), `page` (zero-based, default `0`), `size` (default `20`, max `100`). Results are ordered by `createdAt DESC, id DESC`.

### Admin order status transitions (CAP-29)

Only explicitly allowlisted admin transitions are accepted (see the table in
[Core business rules](#core-business-rules)). The request includes both the target
status and the status the admin last saw:

```http
PATCH /api/admin/orders/7/status
Content-Type: application/json
X-CSRF-TOKEN: <token>

{ "status": "CONFIRMED", "expectedStatus": "PENDING" }
```

`expectedStatus` enables stale-update detection: a conflict answers `409` with
`code: "STALE_UPDATE"`, `expectedStatus`, and `currentStatus`. Invalid transitions
answer `409` with `code: "INVALID_TRANSITION"`, `fromStatus`, and `toStatus`.
Admin cancellation (`PENDING`/`CONFIRMED` → `CANCELLED`) restores stock using the
CAP-27 rules (locked order/products, ascending product-id order, full rollback on
failure).

### Public Product REST API (CAP-14)

| Method | Endpoint | Description | Success | Errors |
|---|---|---|---|---|
| GET | `/api/products` | List active products with pagination | `200 OK` | `400` invalid pagination |
| GET | `/api/products/{id}` | Retrieve an active product by ID | `200 OK` | `404` product not found or inactive |

Query parameters: `page` (zero-based, default `0`), `size` (1–50, default `10`).
Products are sorted by ID ascending; only active products are returned. The response
uses Spring Data's `Page` structure (`content`, `totalElements`, `totalPages`,
`number`, `size`). Example detail response:

```json
{ "id": 1, "name": "Wireless Mouse", "description": "Ergonomic wireless mouse",
  "price": 29.99, "stockQuantity": 15, "active": true,
  "categoryId": 2, "categoryName": "Electronics" }
```

### Customer Product Detail (CAP-16)

The detail page at `/products/{id}` is public and rendered by
`templates/products/detail.html`. It shows the product name/description/category/
price, an image gallery ordered by `position ASC`, stock state, and a published-review
summary (average rating + approved count). Only active products can be opened; missing
or inactive products return `404`.

### Customer Product Reviews (CAP-31)

| Method | Endpoint | Description | Success | Errors |
|---|---|---|---|---|
| GET | `/api/products/{productId}/reviews` | Published reviews + summary + own review | `200` | `404` unknown/inactive product |
| POST | `/api/products/{productId}/reviews` | Create review | `201` | `400` validation, `403` CSRF/role, `409` duplicate/ineligible |
| PUT | `/api/reviews/{reviewId}` | Update own review | `200` | `400` validation, `403` CSRF/role/not owner, `404` |
| DELETE | `/api/reviews/{reviewId}` | Delete own review | `204` | `403` CSRF/role/not owner, `404` |

Rules are summarised in [Core business rules](#core-business-rules). Automated
coverage: `ReviewApiIntegrationTest`, `CustomerReviewServiceTest`,
`AdminReviewApiContractTest`.

### Customer Marketplace Activity Dashboard

CAP-39 mobile, tablet and desktop evidence for the customer and admin dashboards, including the responsive/keyboard checks: [dashboard UI evidence](docs/ui-evidence/cap39.md).

`/dashboard` (rendered by `templates/dashboard.html`) and `GET /api/dashboard`
aggregate the authenticated customer's own recent orders, order status counts, cart
summary, default address, review summary, and review opportunities. Strict owner
scoping is applied to every query. Coverage: `DashboardServiceTest`,
`DashboardIntegrationTest`.

### Customer Cart REST API (CAP-18/19/21/22)

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/cart` | Retrieve the authenticated customer's cart |
| POST | `/api/cart/items` | Add a product (`{"productId":10,"quantity":2}`) |
| PATCH | `/api/cart/items/{itemId}` | Change quantity (`{"quantity":2}`) |
| DELETE | `/api/cart/items/{itemId}` | Remove an owned cart item |

All mutations return the updated `CartResponse` (`cartId`, `items`, `subtotal`).
`itemId` identifies a **cart item**, not a product. Prices are read live from
PostgreSQL (`BigDecimal`); `available` indicates the product is active with
sufficient stock. A cart does not reserve inventory. Adding the same product
increases its existing quantity; the combined quantity cannot exceed current stock.
Concurrent additions for the same customer are serialized on the customer row lock.
Adding a product with no existing cart creates one; `GET` never creates a cart.
Unavailable items stay in the cart/subtotal and can still be removed. Coverage:
`CartServiceTest`, `CartApiControllerTest`.

### Customer Delivery Addresses

`/addresses` (UI) and `/api/addresses` (JSON) manage the authenticated customer's own
addresses. Create/update fields: `title` (≤100), `city` (≤100), `district` (≤100),
`addressLine` (≤200), `phone` (≤20) — all required/nonblank; `defaultAddress` is
optional. Endpoints:
`GET /api/addresses`, `GET /api/addresses/default`, `POST /api/addresses`,
`PUT /api/addresses/{id}`, `DELETE /api/addresses/{id}`.

### Transactional Order Creation and Snapshots (CAP-24)

`CheckoutService.checkout(email, deliveryAddressId)` creates the order, order-item
snapshots, and delivery-address snapshot in a single transaction; cart items are
cleared only on success. Client-supplied prices/totals are never accepted.
Server-side pricing uses `BigDecimal` with `RoundingMode.HALF_UP`; `subtotal ==
total`. Persisted snapshots are immutable (`updatable=false`, unmodifiable
collections, guarded setters). Coverage: `CheckoutServiceIntegrationTest` (29 tests).

### Concurrent Checkout Inventory (CAP-25)

Checkout acquires pessimistic write locks on product rows in ascending product-ID
order; products are refreshed before stock/price checks; stock decrement shares the
transaction with order persistence and cart clearing. Insufficient stock or an
inactive product throws `ConflictException` (HTTP `409`). Covered by PostgreSQL
integration tests for oversell, multi-product rollback, and stock restoration.

### Customer Order Cancellation (CAP-27)

Customers can cancel their own orders while `PENDING` or `CONFIRMED`
(`OrderStatus.isCancellable()`). `POST /orders/{id}/cancel` /
`POST /api/orders/{id}/cancel` restore purchased quantities within one transaction,
locking customer, order, and products (ascending ID order). `SHIPPED`, `DELIVERED`,
and `CANCELLED` are not cancellable; `cancellable` is exposed in order detail.
Coverage: `OrderServiceTest`, `OrderCancellationIntegrationTest`,
`OrderApiControllerTest`, `OrderPageControllerTest`.

### CAP-30: Checkout rollback, tampering, and race tests

Automated tests verify server pricing cannot be overridden, foreign-address and
inactive-product rejection, oversell prevention, consistent lock ordering, full
rollback on failure, and that concurrent customer cancellation and admin shipping
cannot both succeed. Run with `./mvnw test` (full regression) or the individual
commands referenced in the feature section above.

### API Error Handling

Controller-handled API exceptions use Spring `ProblemDetail` responses
(`application/problem+json`). Authentication endpoints with plain-text responses and
redirects/CSRF failures generated by Spring Security are exceptions (see
[`docs/api.md`](docs/api.md#authentication-csrf-and-errors)). Examples:

- `400 Validation failed` — `{"title":"Validation failed","status":400,"detail":"One or more fields are invalid.","errors":{"email":"Email must be valid"}}`
- `403 Forbidden` — `{"title":"Forbidden","status":403,"detail":"You do not have permission to access this resource."}`
- `404 Resource not found` — `{"title":"Resource not found","status":404,"detail":"The requested resource was not found."}`
- `409 Conflict` — `{"title":"Conflict","status":409,"detail":"Email is already registered"}`
- `500 Internal server error` — `{"title":"Internal server error","status":500,"detail":"An unexpected error occurred."}`

Internal exception messages, stack traces, SQL errors, and other sensitive details
are not exposed in API responses.
