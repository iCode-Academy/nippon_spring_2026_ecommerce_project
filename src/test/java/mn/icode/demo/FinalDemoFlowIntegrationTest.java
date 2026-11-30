package mn.icode.demo;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.transaction.Transactional;
import mn.icode.entity.Address;
import mn.icode.entity.Cart;
import mn.icode.entity.CartItem;
import mn.icode.entity.Order;
import mn.icode.entity.Product;
import mn.icode.entity.Review;
import mn.icode.entity.User;
import mn.icode.model.OrderStatus;
import mn.icode.model.ReviewStatus;
import mn.icode.model.Role;
import mn.icode.repository.AddressRepository;
import mn.icode.repository.CartItemRepository;
import mn.icode.repository.CartRepository;
import mn.icode.repository.CategoryRepository;
import mn.icode.repository.OrderRepository;
import mn.icode.repository.ProductRepository;
import mn.icode.repository.ReviewRepository;
import mn.icode.repository.UserRepository;
import mn.icode.service.AdminAnalyticsService;

/**
 * CAP-40 automated end-to-end verification of the deterministic demo seed and
 * every required demonstration scenario.
 *
 * <p>Runs the {@code demo} seeder (via the {@code demo} profile) against a
 * dedicated in-memory H2 database (isolated from the shared {@code testdb} used
 * by other {@code test}-profile tests) and then exercises the whole demo script
 * programmatically through the HTTP layer: both roles + RBAC, search, cart,
 * checkout, transition/cancellation, review moderation, dashboards/analytics,
 * and a rejected invalid operation.</p>
 *
 * <p>Each test method is transactional and rolls back, so the committed demo
 * baseline remains identical for every method, and no existing test is
 * affected.</p>
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:demoflowdb")
@AutoConfigureMockMvc
@ActiveProfiles({ "test", "demo" })
@Transactional
class FinalDemoFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AddressRepository addressRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private CartRepository cartRepository;
    @Autowired
    private CartItemRepository cartItemRepository;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private AdminAnalyticsService adminAnalyticsService;

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private User customer() {
        return userRepository.findByEmail(DemoData.CUSTOMER_EMAIL).orElseThrow();
    }

    private Product product(String name) {
        return productRepository.findAll().stream()
                .filter(p -> p.getName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing demo product: " + name));
    }

    private Order customerOrder(OrderStatus status) {
        Long customerId = customer().getId();
        return orderRepository.findAll().stream()
                .filter(o -> o.getStatus() == status && o.getUser().getId().equals(customerId))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing demo order in status " + status));
    }

    private String json(String body) {
        return body;
    }

    // ------------------------------------------------------------------
    // 1. Deterministic seed + credentials
    // ------------------------------------------------------------------

    @Test
    void demoSeed_producesDeterministicFixtureAndWorkingCredentials() throws Exception {
        // Both roles exist with the known demo emails.
        User admin = userRepository.findByEmail(DemoData.ADMIN_EMAIL).orElseThrow();
        assertEquals(Role.ADMIN, admin.getRole());
        assertTrue(admin.isEnabled());

        User demoCustomer = customer();
        assertEquals(Role.CUSTOMER, demoCustomer.getRole());
        assertTrue(demoCustomer.isEnabled());

        User reviewer = userRepository.findByEmail(DemoData.REVIEWER_EMAIL).orElseThrow();
        assertEquals(Role.CUSTOMER, reviewer.getRole());

        // Rich catalog: 4 categories, 12 products (11 active, 1 inactive, 1 out-of-stock).
        assertEquals(4, categoryRepository.count());
        assertEquals(12, productRepository.count());
        assertEquals(11, productRepository.findAll().stream().filter(Product::isActive).count());
        assertEquals(1, productRepository.findAll().stream().filter(p -> !p.isActive()).count());
        assertEquals(0, product(DemoData.PRODUCT_SMART_WATCH).getStockQuantity());

        // Orders span every lifecycle state.
        assertEquals(6, orderRepository.count());
        for (OrderStatus status : OrderStatus.values()) {
            assertTrue(orderRepository.findAll().stream().anyMatch(o -> o.getStatus() == status),
                    "Expected at least one order in status " + status);
        }

        // Reviews span moderation states.
        assertEquals(4, reviewRepository.count());
        assertTrue(reviewRepository.findAll().stream()
                .anyMatch(r -> r.getModerationStatus() == ReviewStatus.APPROVED));
        assertTrue(reviewRepository.findAll().stream()
                .anyMatch(r -> r.getModerationStatus() == ReviewStatus.PENDING));

        // A delivered product is left unreviewed for the live moderation demo.
        Long springBootId = product(DemoData.PRODUCT_SPRING_BOOT).getId();
        assertTrue(orderRepository.countOrdersForCustomerContainingProductWithStatus(
                demoCustomer.getId(), springBootId, OrderStatus.DELIVERED) > 0);
        assertFalse(reviewRepository.existsByCustomerIdAndProductId(demoCustomer.getId(), springBootId));

        // The known credentials actually authenticate.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"email\":\"" + DemoData.ADMIN_EMAIL + "\",\"password\":\""
                                + DemoData.ADMIN_PASSWORD + "\"}")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Authentication successful")));
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"email\":\"" + DemoData.CUSTOMER_EMAIL + "\",\"password\":\""
                                + DemoData.CUSTOMER_PASSWORD + "\"}")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Authentication successful")));
    }

    // ------------------------------------------------------------------
    // 2. RBAC separation
    // ------------------------------------------------------------------

    @Test
    void customerCannotAccessAdminRoutes() throws Exception {
        mockMvc.perform(get("/api/admin/orders")
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin")
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanAccessAdminRoutes() throws Exception {
        mockMvc.perform(get("/api/admin/orders")
                        .with(user(DemoData.ADMIN_EMAIL).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(6));
    }

    // ------------------------------------------------------------------
    // 3. Search & browse + approved reviews
    // ------------------------------------------------------------------

    @Test
    void searchReturnsMatchingProducts() throws Exception {
        mockMvc.perform(get("/products").param("keyword", "wireless"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(DemoData.PRODUCT_WIRELESS_MOUSE)))
                .andExpect(content().string(not(containsString(DemoData.PRODUCT_MECHANICAL_KEYBOARD))));
    }

    @Test
    void productDetailShowsApprovedReviewsAndHidesPending() throws Exception {
        Long mouseId = product(DemoData.PRODUCT_WIRELESS_MOUSE).getId();
        Long headphonesId = product(DemoData.PRODUCT_NOISE_CANCELLING_HEADPHONES).getId();

        // Approved review is public.
        mockMvc.perform(get("/api/products/{id}/reviews", mouseId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews", hasSize(1)))
                .andExpect(jsonPath("$.summary.publishedReviewCount").value(1))
                .andExpect(content().string(containsString("Superb tracking")));

        // Pending review is hidden.
        mockMvc.perform(get("/api/products/{id}/reviews", headphonesId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews", hasSize(0)))
                .andExpect(jsonPath("$.summary.publishedReviewCount").value(0));
    }

    // ------------------------------------------------------------------
    // 4. Cart with stock validation
    // ------------------------------------------------------------------

    @Test
    void cartAddUpdateAndStockValidation() throws Exception {
        Long mouseId = product(DemoData.PRODUCT_WIRELESS_MOUSE).getId();
        Long smartWatchId = product(DemoData.PRODUCT_SMART_WATCH).getId();

        mockMvc.perform(post("/api/cart/items")
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"productId\":" + mouseId + ",\"quantity\":2}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(2));

        Cart cart = cartRepository.findByUserId(customer().getId()).orElseThrow();
        Long itemId = cartItemRepository.findByCartOrderByIdAsc(cart).stream()
                .filter(i -> i.getProduct().getId().equals(mouseId))
                .findFirst().orElseThrow().getId();

        mockMvc.perform(patch("/api/cart/items/{itemId}", itemId)
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"quantity\":5}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(5));

        // Exceeding stock is rejected.
        mockMvc.perform(post("/api/cart/items")
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"productId\":" + mouseId + ",\"quantity\":9999}")))
                .andExpect(status().isConflict());

        // Out-of-stock product is rejected.
        mockMvc.perform(post("/api/cart/items")
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"productId\":" + smartWatchId + ",\"quantity\":1}")))
                .andExpect(status().isConflict());
    }

    // ------------------------------------------------------------------
    // 5. Checkout
    // ------------------------------------------------------------------

    @Test
    void checkoutCreatesOrderAndDeductsStock() throws Exception {
        User demoCustomer = customer();
        Long mouseId = product(DemoData.PRODUCT_WIRELESS_MOUSE).getId();
        Address address = addressRepository.findByUserIdAndDefaultAddressTrue(demoCustomer.getId()).orElseThrow();

        mockMvc.perform(post("/api/cart/items")
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"productId\":" + mouseId + ",\"quantity\":2}")))
                .andExpect(status().isOk());

        int stockBefore = productRepository.findById(mouseId).orElseThrow().getStockQuantity();

        MvcResult result = mockMvc.perform(post("/checkout")
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER"))
                        .with(csrf())
                        .param("deliveryAddressId", String.valueOf(address.getId())))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String location = result.getResponse().getRedirectedUrl();
        assertNotNull(location);
        assertTrue(location.contains("/orders/"), "Expected redirect to order detail, got: " + location);
        Long newOrderId = Long.parseLong(location.substring(location.lastIndexOf('/') + 1));

        Order order = orderRepository.findById(newOrderId).orElseThrow();
        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertEquals(demoCustomer.getId(), order.getUser().getId());

        // Stock deducted and cart cleared.
        assertEquals(stockBefore - 2, productRepository.findById(mouseId).orElseThrow().getStockQuantity());
        mockMvc.perform(get("/api/cart")
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)));
    }

    // ------------------------------------------------------------------
    // 6. Cancellation rule with stock restoration
    // ------------------------------------------------------------------

    @Test
    void customerCancellationRestoresStock() throws Exception {
        Order pending = customerOrder(OrderStatus.PENDING);
        Long keyboardId = pending.getItems().stream()
                .map(mn.icode.entity.OrderItem::getProductId)
                .findFirst().orElseThrow();

        int stockBefore = productRepository.findById(keyboardId).orElseThrow().getStockQuantity();

        mockMvc.perform(post("/api/orders/{id}/cancel", pending.getId())
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER"))
                        .with(csrf()))
                .andExpect(status().isNoContent());

        assertEquals(OrderStatus.CANCELLED, orderRepository.findById(pending.getId()).orElseThrow().getStatus());
        assertEquals(stockBefore + pending.getItems().get(0).getQuantity(),
                productRepository.findById(keyboardId).orElseThrow().getStockQuantity());
    }

    // ------------------------------------------------------------------
    // 7. Review moderation
    // ------------------------------------------------------------------

    @Test
    void reviewModerationFlow() throws Exception {
        Long springBootId = product(DemoData.PRODUCT_SPRING_BOOT).getId();

        mockMvc.perform(post("/api/products/{id}/reviews", springBootId)
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"rating\":5,\"comment\":\"Excellent, practical guide.\"}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.moderationStatus").value("PENDING"));

        // Not yet public.
        mockMvc.perform(get("/api/products/{id}/reviews", springBootId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews", hasSize(0)));

        Long reviewId = reviewRepository
                .findByCustomerIdAndProductId(customer().getId(), springBootId)
                .orElseThrow().getId();

        // Admin approves.
        mockMvc.perform(patch("/api/admin/reviews/{id}/publish", reviewId)
                        .with(user(DemoData.ADMIN_EMAIL).roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderationStatus").value("APPROVED"));

        // Now public.
        mockMvc.perform(get("/api/products/{id}/reviews", springBootId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews", hasSize(1)))
                .andExpect(jsonPath("$.summary.publishedReviewCount").value(1));
    }

    // ------------------------------------------------------------------
    // 8. Analytics & dashboards
    // ------------------------------------------------------------------

    @Test
    void analyticsAndDashboardsReflectData() throws Exception {
        mockMvc.perform(get("/api/dashboard")
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderStatusCounts", hasSize(5)))
                .andExpect(jsonPath("$.reviewSummary.pendingCount").value(1))
                .andExpect(jsonPath("$.reviewSummary.approvedCount").value(0))
                .andExpect(jsonPath("$.defaultAddress.city").value("Ulaanbaatar"))
                .andExpect(jsonPath("$.reviewOpportunities", hasSize(2)));

        mockMvc.perform(get("/admin")
                        .with(user(DemoData.ADMIN_EMAIL).roles("ADMIN")))
                .andExpect(status().isOk());

        var analytics = adminAnalyticsService.getDashboardAnalytics();
        assertEquals(2L, analytics.get("customerCount"));
        assertEquals(6L, analytics.get("orderCount"));
        assertEquals(12L, analytics.get("productCount"));
        assertEquals(11L, analytics.get("activeProductCount"));
        assertEquals(1L, analytics.get("inactiveProductCount"));
        assertEquals(3L, analytics.get("lowStockProductCount"));
        assertEquals(0, ((BigDecimal) analytics.get("totalRevenue")).compareTo(new BigDecimal("482.89")));
    }

    // ------------------------------------------------------------------
    // 9. Rejected invalid operation
    // ------------------------------------------------------------------

    @Test
    void invalidOrderTransitionRejected() throws Exception {
        Order delivered = customerOrder(OrderStatus.DELIVERED);

        mockMvc.perform(patch("/api/admin/orders/{id}/status", delivered.getId())
                        .with(user(DemoData.ADMIN_EMAIL).roles("ADMIN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"status\":\"CONFIRMED\",\"expectedStatus\":\"DELIVERED\"}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"))
                .andExpect(jsonPath("$.fromStatus").value("DELIVERED"))
                .andExpect(jsonPath("$.toStatus").value("CONFIRMED"));
    }

    // ------------------------------------------------------------------
    // 10. Empty / failure state handling
    // ------------------------------------------------------------------

    @Test
    void emptyAndMissingStatesAreHandled() throws Exception {
        // A customer with no cart yet gets an empty cart, not an error.
        mockMvc.perform(get("/api/cart")
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.subtotal").value(0));

        // A missing product returns a clean 404.
        mockMvc.perform(get("/api/products/999999"))
                .andExpect(status().isNotFound());

        // Reviewing a product the customer never had delivered is rejected.
        Long artOfWarId = product(DemoData.PRODUCT_ART_OF_WAR).getId();
        mockMvc.perform(post("/api/products/{id}/reviews", artOfWarId)
                        .with(user(DemoData.CUSTOMER_EMAIL).roles("CUSTOMER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"rating\":4,\"comment\":\"I never bought this.\"}")))
                .andExpect(status().isConflict());
    }
}
