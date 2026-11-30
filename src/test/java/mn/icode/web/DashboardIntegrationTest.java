package mn.icode.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import jakarta.transaction.Transactional;
import mn.icode.entity.Address;
import mn.icode.entity.Cart;
import mn.icode.entity.CartItem;
import mn.icode.entity.Category;
import mn.icode.entity.Order;
import mn.icode.entity.OrderItem;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DashboardIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    private Category category;

    @BeforeEach
    void setUp() {
        category = categoryRepository.save(new Category("Dashboard " + UUID.randomUUID()));
    }

    private User saveCustomer(String email) {
        User user = new User();
        user.setFirstName("First");
        user.setLastName("Last");
        user.setEmail(email);
        user.setPassword("secret");
        user.setRole(Role.CUSTOMER);
        return userRepository.save(user);
    }

    private Product saveProduct(String name, String price) {
        return productRepository.save(
                new Product(category, name, "Test product", new BigDecimal(price), 50, true));
    }

    private Order saveOrder(User customer, Product product, OrderStatus status, int quantity) {
        Order order = new Order();
        order.setUser(customer);
        order.setShipCity("Ulaanbaatar");
        order.setShipDistrict("Sukhbaatar");
        order.setShipAddressLine("Peace Ave 1");
        order.setShipPhone("99112233");
        order.addItem(OrderItem.from(product, quantity));
        order.recalcTotals();
        order.setStatus(status);
        return orderRepository.save(order);
    }

    private Cart saveCartWithItem(User customer, Product product, int quantity) {
        Cart cart = cartRepository.findByUserId(customer.getId())
                .orElseGet(() -> cartRepository.save(new Cart(customer)));
        CartItem item = new CartItem();
        item.setCart(cart);
        item.setProduct(product);
        item.setQuantity(quantity);
        cartItemRepository.save(item);
        return cart;
    }

    private void saveDefaultAddress(User customer, String city) {
        Address address = new Address();
        address.setUser(customer);
        address.setTitle("Home");
        address.setCity(city);
        address.setDistrict("District");
        address.setAddressLine("Street 1");
        address.setPhone("99112233");
        address.setDefaultAddress(true);
        addressRepository.save(address);
    }

    private void saveReview(User customer, Product product, ReviewStatus status) {
        Review review = new Review(customer, product, 4, "Nice product");
        ReflectionTestUtils.setField(review, "moderationStatus", status);
        reviewRepository.save(review);
    }

    // --- Populated dashboard ---

    @Test
    void dashboard_populatedCustomer_rendersAllSections() throws Exception {
        String email = "dash-" + UUID.randomUUID() + "@example.com";
        User customer = saveCustomer(email);

        Product pen = saveProduct("Fountain Pen", "10.00");
        Product notebook = saveProduct("Notebook", "20.00");
        Product mug = saveProduct("Mug", "5.00");

        saveOrder(customer, pen, OrderStatus.DELIVERED, 1);
        saveOrder(customer, notebook, OrderStatus.DELIVERED, 1);
        saveOrder(customer, mug, OrderStatus.PENDING, 2);

        saveCartWithItem(customer, notebook, 2);
        saveCartWithItem(customer, mug, 1);

        saveDefaultAddress(customer, "Ulaanbaatar");

        saveReview(customer, pen, ReviewStatus.APPROVED);

        mockMvc.perform(get("/dashboard").with(user(email).roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(content().string(containsString("Dashboard")))
                .andExpect(content().string(containsString("Order status")))
                .andExpect(content().string(containsString("Recent orders")))
                .andExpect(content().string(containsString("Cart")))
                .andExpect(content().string(containsString("Default address")))
                .andExpect(content().string(containsString("Reviews")))
                .andExpect(content().string(containsString("class=\"muted recent-order-date\"")))
                .andExpect(content().string(containsString("<time")))
                .andExpect(content().string(containsString("datetime=\"")))
                .andExpect(content().string(containsString("Ulaanbaatar")))
                .andExpect(content().string(containsString("Notebook")))
                // The already-reviewed pen must not appear as an opportunity.
                .andExpect(content().string(not(containsString("Fountain Pen"))))
                .andExpect(content().string(containsString("Write a review")));
    }

    @Test
    void apiDashboard_populatedCustomer_returnsExactMetrics() throws Exception {
        String email = "api-" + UUID.randomUUID() + "@example.com";
        User customer = saveCustomer(email);

        Product pen = saveProduct("Fountain Pen", "10.00");
        Product notebook = saveProduct("Notebook", "20.00");
        Product mug = saveProduct("Mug", "5.00");

        saveOrder(customer, pen, OrderStatus.DELIVERED, 1);
        saveOrder(customer, notebook, OrderStatus.DELIVERED, 1);
        saveOrder(customer, mug, OrderStatus.PENDING, 2);

        saveCartWithItem(customer, notebook, 2);
        saveCartWithItem(customer, mug, 1);

        saveDefaultAddress(customer, "Ulaanbaatar");

        saveReview(customer, pen, ReviewStatus.APPROVED);

        mockMvc.perform(get("/api/dashboard").with(user(email).roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recentOrders", hasSize(3)))
                .andExpect(jsonPath("$.orderStatusCounts", hasSize(5)))
                .andExpect(jsonPath("$.orderStatusCounts[0].status").value("PENDING"))
                .andExpect(jsonPath("$.orderStatusCounts[0].count").value(1))
                .andExpect(jsonPath("$.orderStatusCounts[3].status").value("DELIVERED"))
                .andExpect(jsonPath("$.orderStatusCounts[3].count").value(2))
                .andExpect(jsonPath("$.cartSummary.itemCount").value(2))
                .andExpect(jsonPath("$.cartSummary.totalQuantity").value(3))
                .andExpect(jsonPath("$.cartSummary.subtotal").value(45.00))
                .andExpect(jsonPath("$.defaultAddress.city").value("Ulaanbaatar"))
                .andExpect(jsonPath("$.reviewSummary.totalReviews").value(1))
                .andExpect(jsonPath("$.reviewSummary.approvedCount").value(1))
                .andExpect(jsonPath("$.reviewSummary.pendingCount").value(0))
                .andExpect(jsonPath("$.reviewSummary.rejectedCount").value(0))
                .andExpect(jsonPath("$.reviewOpportunities", hasSize(1)))
                .andExpect(jsonPath("$.reviewOpportunities[0].productId").value(notebook.getId()))
                .andExpect(jsonPath("$.reviewOpportunities[0].productName").value("Notebook"));
    }

    // --- Strict owner isolation ---

    @Test
    void apiDashboard_ownerIsolation_customerNeverSeesAnotherCustomersData() throws Exception {
        String emailA = "iso-a-" + UUID.randomUUID() + "@example.com";
        String emailB = "iso-b-" + UUID.randomUUID() + "@example.com";
        User customerA = saveCustomer(emailA);
        User customerB = saveCustomer(emailB);

        Product aProduct = saveProduct("A Product", "11.00");
        Product bProduct = saveProduct("B Product", "99.00");

        Order aOrder = saveOrder(customerA, aProduct, OrderStatus.PENDING, 1);
        saveOrder(customerB, bProduct, OrderStatus.DELIVERED, 1);

        saveCartWithItem(customerA, aProduct, 3);
        saveCartWithItem(customerB, bProduct, 1);

        saveDefaultAddress(customerA, "City A");
        saveDefaultAddress(customerB, "City B");

        saveReview(customerA, aProduct, ReviewStatus.APPROVED);

        mockMvc.perform(get("/api/dashboard").with(user(emailA).roles("CUSTOMER")))
                .andExpect(status().isOk())
                // Only customer A's order is visible.
                .andExpect(jsonPath("$.recentOrders", hasSize(1)))
                .andExpect(jsonPath("$.recentOrders[0].id").value(aOrder.getId()))
                .andExpect(jsonPath("$.recentOrders[0].status").value("PENDING"))
                // Only customer A's cart.
                .andExpect(jsonPath("$.cartSummary.itemCount").value(1))
                .andExpect(jsonPath("$.cartSummary.totalQuantity").value(3))
                .andExpect(jsonPath("$.cartSummary.subtotal").value(33.00))
                // Only customer A's default address.
                .andExpect(jsonPath("$.defaultAddress.city").value("City A"))
                // Customer A reviewed aProduct, so no opportunities leak from B.
                .andExpect(jsonPath("$.reviewOpportunities", hasSize(0)))
                .andExpect(jsonPath("$.reviewSummary.totalReviews").value(1));
    }

    // --- Empty state for a brand-new customer ---

    @Test
    void dashboard_newCustomer_rendersActionableEmptyStates() throws Exception {
        String email = "empty-" + UUID.randomUUID() + "@example.com";
        saveCustomer(email);

        mockMvc.perform(get("/dashboard").with(user(email).roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(content().string(containsString("No orders yet")))
                .andExpect(content().string(containsString("Browse products")))
                .andExpect(content().string(containsString("Your cart is empty")))
                .andExpect(content().string(containsString("Start shopping")))
                .andExpect(content().string(containsString("No default address set")))
                .andExpect(content().string(containsString("Add an address")))
                .andExpect(content().string(containsString("No reviews yet")));
    }

    @Test
    void apiDashboard_newCustomer_returnsZeroedMetrics() throws Exception {
        String email = "empty-api-" + UUID.randomUUID() + "@example.com";
        saveCustomer(email);

        mockMvc.perform(get("/api/dashboard").with(user(email).roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recentOrders", hasSize(0)))
                .andExpect(jsonPath("$.orderStatusCounts", hasSize(5)))
                .andExpect(jsonPath("$.orderStatusCounts[0].count").value(0))
                .andExpect(jsonPath("$.cartSummary.itemCount").value(0))
                .andExpect(jsonPath("$.cartSummary.totalQuantity").value(0))
                .andExpect(jsonPath("$.cartSummary.subtotal").value(0))
                .andExpect(jsonPath("$.defaultAddress").value(nullValue()))
                .andExpect(jsonPath("$.reviewSummary.totalReviews").value(0))
                .andExpect(jsonPath("$.reviewOpportunities", hasSize(0)));
    }

    // --- Unauthenticated and unauthorized access ---

    @Test
    void dashboard_unauthenticated_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/api/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "/login"));
    }

    @Test
    void dashboard_adminRole_isForbidden() throws Exception {
        mockMvc.perform(get("/dashboard").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/dashboard").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }
}
