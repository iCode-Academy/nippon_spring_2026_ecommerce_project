# CAP-39 — final dashboard UI quality evidence

Captured from the running Spring Boot/Thymeleaf application in headless Firefox 158 with an isolated H2 demo dataset (one CUSTOMER, one ADMIN, two products, two orders, one cart item, one address, one approved review). Both accounts use the same seeded data; no screenshots show real customer records. These are full-page screenshots at `window.innerWidth` **390px mobile**, **768px tablet**, and **1440px desktop** (device pixel ratio 1). Firefox's vertical scrollbar occupies 12px, so the PNG image widths are 378px, 756px and 1428px respectively.

| Dashboard | Mobile · 390px | Tablet · 768px | Desktop · 1440px |
|---|---|---|---|
| Customer `/dashboard` | [Screenshot](cap39-customer-dashboard-mobile.png) | [Screenshot](cap39-customer-dashboard-tablet.png) | [Screenshot](cap39-customer-dashboard-desktop.png) |
| Admin `/admin` | [Screenshot](cap39-admin-dashboard-mobile.png) | [Screenshot](cap39-admin-dashboard-tablet.png) | [Screenshot](cap39-admin-dashboard-desktop.png) |

## Checks performed

- At all three widths, the document scroll width did not exceed the viewport width; customer summary cards and admin status cards wrapped without clipping. On mobile, both admin tables overflowed *inside* their labelled table regions (308px visible, 640px scrollable), without widening the page. The mobile admin navigation strip includes a visible scroll hint.
- In both dashboards, Tab focused **Skip to main content** and then the brand link in order. All visible main/side navigation links had accessible names. Admin table regions have a heading label, keyboard focus (`tabindex="0"`), semantic column headers and a caption. With the order table focused on mobile, **Right Arrow** scrolled its content; order links have unique names (for example, “View order #91002”). Focus-visible outlines are supplied by the shared stylesheet.
- Admin active navigation and customer account navigation identify the current page with `aria-current="page"`. The dashboard action links have at least 44px-high targets. Both dashboard templates use the shared flash region with `aria-live="polite"` and `role="status"` / `role="alert"` for success/error messages.
- Empty customer orders, cart, addresses and review opportunities, plus admin recent-order and recent-review empty states, are rendered and covered by the dashboard/page tests. Anonymous visitors are redirected to login and non-authorized roles receive 403. The screenshots use populated states so the overflow behavior of actual tables and cards can be inspected.

Run automated dashboard and navigation checks with `./mvnw -Dtest=DashboardIntegrationTest,PageNavigationTest test`.
