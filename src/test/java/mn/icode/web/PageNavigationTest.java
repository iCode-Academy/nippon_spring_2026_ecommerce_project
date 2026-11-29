package mn.icode.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import mn.icode.config.SecurityConfig;
import mn.icode.controller.AdminPageController;
import mn.icode.controller.AdminProductController;
import mn.icode.controller.PageController;
import mn.icode.dto.CartItemResponse;
import mn.icode.dto.CartResponse;
import mn.icode.entity.Category;
import mn.icode.entity.Order;
import mn.icode.entity.Product;
import mn.icode.entity.Review;
import mn.icode.entity.User;
import mn.icode.exception.ConflictException;
import mn.icode.model.OrderStatus;
import mn.icode.model.Role;
import mn.icode.model.ReviewStatus;
import mn.icode.repository.OrderRepository;
import mn.icode.repository.ProductRepository;
import mn.icode.repository.UserRepository;
import mn.icode.service.AdminAnalyticsService;
import mn.icode.service.CartService;
import mn.icode.service.UserService;

@WebMvcTest(controllers = { PageController.class, AdminPageController.class,
                AdminProductController.class })
@Import(SecurityConfig.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class PageNavigationTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private ProductRepository productRepository;

        @MockitoBean
        private OrderRepository orderRepository;

        @MockitoBean
        private UserRepository userRepository;

        @MockitoBean
        private UserService userService;

        @MockitoBean
        private CartService cartService;

        @MockitoBean
        private AdminAnalyticsService adminAnalyticsService;

        private static User customer() {
                User user = new User();
                user.setId(1L);
                user.setFirstName("Nora");
                user.setLastName("Test");
                user.setEmail("nora@example.com");
                user.setPassword("secret");
                user.setRole(Role.CUSTOMER);
                return user;
        }

        // --- Navigation differs by audience ---

        @Test
        void anonymousUsersSeePublicNavigation() throws Exception {
                when(productRepository.findByActiveTrue(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
                mockMvc.perform(get("/"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("index"))
                                .andExpect(content().string(containsString("Featured products")))
                                .andExpect(content().string(containsString("No products yet")))
                                .andExpect(content().string(containsString("Sign in")))
                                .andExpect(content().string(containsString("Register")))
                                .andExpect(content().string(containsString("href=\"/products\"")))
                                .andExpect(content().string(not(containsString("href=\"/profile\""))))
                                .andExpect(content().string(not(containsString("href=\"/cart\""))))
                                .andExpect(content().string(not(containsString("/admin"))));
        }

        @Test
        void anonymousHomepageShowsAvailableProductsWithoutCartActions() throws Exception {
                Product product = new Product(new Category("Stationery"), "Fountain Pen",
                                "Smooth writing", new BigDecimal("12.50"), 5, true);
                org.springframework.test.util.ReflectionTestUtils.setField(product, "id", 7L);
                when(productRepository.findByActiveTrue(any(Pageable.class)))
                                .thenReturn(new PageImpl<>(List.of(product)));

                mockMvc.perform(get("/"))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("Fountain Pen")))
                                .andExpect(content().string(containsString("href=\"/products/7\"")))
                                .andExpect(content().string(containsString("Sign in to add to cart")))
                                .andExpect(content().string(not(containsString("class=\"btn btn-sm btn-primary js-add-to-cart\""))));
        }

        @Test
        void anonymousUsersAreSentToLoginForProtectedPages() throws Exception {
                mockMvc.perform(get("/home"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/login"));

                mockMvc.perform(get("/orders"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/login"));

                mockMvc.perform(get("/cart"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/login"));

                mockMvc.perform(get("/profile"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/login"));

                mockMvc.perform(get("/admin"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/login"));

                mockMvc.perform(get("/admin/products"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/login"));
        }

        @Test
        void customersSeeCustomerNavigationWithoutAdminLink() throws Exception {
                when(productRepository.findByActiveTrue()).thenReturn(List.of());

                mockMvc.perform(get("/home").with(user("nora@example.com").roles("CUSTOMER")))
                                .andExpect(status().isOk())
                                .andExpect(view().name("home"))
                                .andExpect(content().string(containsString("href=\"/products\"")))
                                .andExpect(content().string(containsString("<summary")))
                                .andExpect(content().string(containsString("My orders")))
                                .andExpect(content().string(containsString("href=\"/profile\"")))
                                .andExpect(content().string(containsString("action=\"/logout\"")))
                                .andExpect(content().string(not(containsString("/admin"))));
        }

        @Test
        void customersCannotOpenAdminPages() throws Exception {
                mockMvc.perform(get("/admin").with(user("nora@example.com").roles("CUSTOMER")))
                                .andExpect(status().isForbidden());
        }

        @Test
        void adminsSeeAdminNavigation() throws Exception {
                when(userRepository.findAll()).thenReturn(List.of());
                when(userRepository.count()).thenReturn(0L);
                when(orderRepository.count()).thenReturn(0L);
                when(productRepository.count()).thenReturn(0L);

                mockMvc.perform(get("/admin").with(user("boss@example.com").roles("ADMIN")))
                                .andExpect(status().isOk())
                                .andExpect(view().name("admin/dashboard"))
                                .andExpect(content().string(containsString("aria-label=\"Admin navigation\"")))
                                .andExpect(content().string(containsString("href=\"/admin/products\"")))
                                .andExpect(content().string(containsString("href=\"/admin/categories\"")))
                                .andExpect(content().string(containsString("action=\"/logout\"")))
                                .andExpect(content().string(not(containsString("Delivery addresses"))))
                                .andExpect(content().string(containsString("Admin dashboard")))
                                .andExpect(content().string(containsString("No orders yet.")))
                                .andExpect(content().string(containsString("No reviews yet.")))
                                .andExpect(content().string(containsString("Manage products")));
        }

        @Test
        void adminDashboardTablesHaveKeyboardScrollableLabelledRegions() throws Exception {
                Order order = mock(Order.class);
                when(order.getId()).thenReturn(7L);
                when(order.getUser()).thenReturn(customer());
                when(order.getStatus()).thenReturn(OrderStatus.PENDING);
                when(order.getTotal()).thenReturn(new BigDecimal("12.50"));
                when(order.getCreatedAt()).thenReturn(Instant.parse("2026-11-27T10:00:00Z"));

                Review review = mock(Review.class);
                Product product = mock(Product.class);
                when(review.getCustomer()).thenReturn(customer());
                when(review.getProduct()).thenReturn(product);
                when(product.getName()).thenReturn("Notebook");
                when(review.getRating()).thenReturn(5);
                when(review.getModerationStatus()).thenReturn(ReviewStatus.PENDING);
                when(review.getCreatedAt()).thenReturn(LocalDateTime.parse("2026-11-27T10:00:00"));

                when(adminAnalyticsService.getDashboardAnalytics()).thenReturn(Map.of(
                                "customerCount", 1L,
                                "orderCount", 1L,
                                "productCount", 1L,
                                "totalRevenue", new BigDecimal("12.50"),
                                "activeProductCount", 1L,
                                "inactiveProductCount", 0L,
                                "lowStockProductCount", 0L,
                                "ordersByStatus", Map.of(OrderStatus.PENDING, 1L),
                                "recentOrders", List.of(order),
                                "recentReviews", List.of(review)));

                mockMvc.perform(get("/admin").with(user("boss@example.com").roles("ADMIN")))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("href=\"#main\"")))
                                .andExpect(content().string(containsString("aria-current=\"page\"")))
                                .andExpect(content().string(containsString("Scroll to see more navigation links")))
                                .andExpect(content().string(containsString(
                                                "role=\"region\" aria-labelledby=\"recent-orders-heading\"")))
                                .andExpect(content().string(containsString(
                                                "role=\"region\" aria-labelledby=\"recent-reviews-heading\"")))
                                .andExpect(content().string(containsString("tabindex=\"0\"")))
                                .andExpect(content().string(containsString("scope=\"col\"")))
                                .andExpect(content().string(containsString("aria-label=\"View order #7\"")))
                                .andExpect(content().string(containsString("href=\"/admin/orders/7\"")));
        }

        @Test
        void adminsCanOpenProductManagementPage() throws Exception {
                mockMvc.perform(get("/admin/products")
                                .with(user("boss@example.com").roles("ADMIN")))
                                .andExpect(status().isOk())
                                .andExpect(view().name("admin/products"))
                                .andExpect(content().string(containsString("Manage Products")))
                                .andExpect(content().string(containsString("js/admin-products.js")))
                                .andExpect(content().string(containsString("href=\"/admin/products\"")));
        }

        @Test
        void customersCannotOpenProductManagementPage() throws Exception {
                mockMvc.perform(get("/admin/products")
                                .with(user("nora@example.com").roles("CUSTOMER")))
                                .andExpect(status().isForbidden());
        }

        // --- Failure and empty states ---

        @Test
        void cartPageShowsEmptyStateAndRequiresCustomerRole() throws Exception {
                when(cartService.getCart("nora@example.com"))
                                .thenReturn(new CartResponse(null, List.of(), BigDecimal.ZERO));

                mockMvc.perform(get("/cart"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/login"));
                mockMvc.perform(get("/cart").with(user("boss@example.com").roles("ADMIN")))
                                .andExpect(status().isForbidden());
                mockMvc.perform(get("/cart").with(user("nora@example.com").roles("CUSTOMER")))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("Your cart is empty")))
                                .andExpect(content().string(containsString("id=\"continue-shopping\"")))
                                .andExpect(content().string(containsString("id=\"cart-loading\"")));
        }

        @Test
        void cartPageShowsServerPricesAndUnavailableWarning() throws Exception {
                CartItemResponse item = new CartItemResponse(3L, 7L, "Notebook", 2,
                                new BigDecimal("12.50"), false, new BigDecimal("25.00"));
                when(cartService.getCart("nora@example.com"))
                                .thenReturn(new CartResponse(1L, List.of(item), new BigDecimal("25.00")));

                mockMvc.perform(get("/cart").with(user("nora@example.com").roles("CUSTOMER")))
                                .andExpect(status().isOk())
                                .andExpect(content()
                                                .string(containsString("Unavailable: inactive or insufficient stock")))
                                .andExpect(content().string(containsString("25.00")))
                                .andExpect(content().string(containsString("Remove Notebook from cart")))
                                .andExpect(content().string(containsString("href=\"/checkout\"")))
                                .andExpect(content().string(containsString("Proceed to checkout")))
                                .andExpect(content().string(containsString("data-available=\"false\"")));
        }

        @Test
        void shopShowsEmptyStateWhenNoProducts() throws Exception {
                when(productRepository.findByActiveTrue()).thenReturn(List.of());

                mockMvc.perform(get("/home").with(user("nora@example.com").roles("CUSTOMER")))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("No products yet")));
        }

        @Test
        void shopShowsProductCardsWhenProductsExist() throws Exception {
                Product product = new Product(new Category("Stationery"), "Fountain Pen",
                                "Smooth writing", new BigDecimal("12.50"), 5, true);
                org.springframework.test.util.ReflectionTestUtils.setField(product, "id", 7L);
                when(productRepository.findByActiveTrue()).thenReturn(List.of(product));

                mockMvc.perform(get("/home").with(user("nora@example.com").roles("CUSTOMER")))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("Fountain Pen")))
                                .andExpect(content().string(containsString("Stationery")))
                                .andExpect(content().string(containsString("href=\"/products/7\"")))
                                .andExpect(content().string(containsString("View details")));
        }

        @Test
        void ordersShowsEmptyStateWhenCustomerHasNoOrders() throws Exception {
                when(userRepository.findByEmail("nora@example.com"))
                                .thenReturn(Optional.of(customer()));
                when(orderRepository.findByUserIdOrderByCreatedAtDesc(1L))
                                .thenReturn(List.of());

                mockMvc.perform(get("/orders").with(user("nora@example.com").roles("CUSTOMER")))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("No orders yet")));
        }

        @Test
        void ordersShowsTableRowsWhenOrdersExist() throws Exception {
                Order order = new Order();
                order.setUser(customer());
                order.setStatus(OrderStatus.PENDING);

                org.springframework.test.util.ReflectionTestUtils.setField(order, "total",
                                new BigDecimal("19.99"));
                org.springframework.test.util.ReflectionTestUtils.setField(order, "subtotal",
                                new BigDecimal("19.99"));
                org.springframework.test.util.ReflectionTestUtils.setField(order, "id", 7L);
                when(userRepository.findByEmail("nora@example.com"))
                                .thenReturn(Optional.of(customer()));
                when(orderRepository.findByUserIdOrderByCreatedAtDesc(1L))
                                .thenReturn(List.of(order));

                mockMvc.perform(get("/orders").with(user("nora@example.com").roles("CUSTOMER")))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("#7")))
                                .andExpect(content().string(containsString("PENDING")));
        }

        @Test
        void adminDashboardLinksToUserManagementWhenNoUsers() throws Exception {
                when(userRepository.count()).thenReturn(0L);
                when(orderRepository.count()).thenReturn(0L);
                when(productRepository.count()).thenReturn(0L);

                mockMvc.perform(get("/admin").with(user("boss@example.com").roles("ADMIN")))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("Search and manage users")));
        }

        @Test
        void adminDashboardLinksToUserManagementWhenUsersExist() throws Exception {
                when(userRepository.count()).thenReturn(1L);
                when(orderRepository.count()).thenReturn(0L);
                when(productRepository.count()).thenReturn(0L);

                mockMvc.perform(get("/admin").with(user("boss@example.com").roles("ADMIN")))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("/admin/users")));
        }

        @Test
        void loginShowsFailureMessageOnErrorFlag() throws Exception {
                mockMvc.perform(get("/login").param("error", ""))
                                .andExpect(status().isOk())
                                .andExpect(view().name("login"))
                                .andExpect(content().string(
                                                containsString("Invalid email or password")));
        }

        @Test
        void loginShowsLogoutMessageOnLogoutFlag() throws Exception {
                mockMvc.perform(get("/login").param("logout", ""))
                                .andExpect(status().isOk())
                                .andExpect(view().name("login"))
                                .andExpect(content().string(containsString("signed out")));
        }

        // --- Registration form (flash messages, validation, conflict) ---

        @Test
        void validRegistrationRedirectsToLoginWithFlashSuccess() throws Exception {
                mockMvc.perform(post("/register")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("firstName", "Nora")
                                .param("lastName", "Test")
                                .param("email", "nora@example.com")
                                .param("password", "password123"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/login"))
                                .andExpect(flash().attribute("flashSuccess",
                                                containsString("created")));

                verify(userService).registerUser(any(User.class));
        }

        @Test
        void invalidRegistrationReRendersFormWithFieldErrors() throws Exception {
                mockMvc.perform(post("/register")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("firstName", "")
                                .param("lastName", "")
                                .param("email", "not-an-email")
                                .param("password", ""))
                                .andExpect(status().isOk())
                                .andExpect(view().name("register"))
                                .andExpect(model().attributeHasFieldErrors("registration",
                                                "firstName", "lastName", "email", "password"));

                verify(userService, never()).registerUser(any(User.class));
        }

        @Test
        void duplicateEmailShowsGlobalErrorOnForm() throws Exception {
                when(userService.registerUser(any(User.class)))
                                .thenThrow(new ConflictException("Email is already registered"));

                mockMvc.perform(post("/register")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("firstName", "Nora")
                                .param("lastName", "Test")
                                .param("email", "nora@example.com")
                                .param("password", "password123"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("register"))
                                .andExpect(model().attributeHasErrors("registration"))
                                .andExpect(content().string(containsString("already registered")));
        }

        @Test
        void registrationWithoutCsrfTokenIsRejected() throws Exception {
                mockMvc.perform(post("/register")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("firstName", "Nora")
                                .param("lastName", "Test")
                                .param("email", "nora@example.com")
                                .param("password", "password123"))
                                .andExpect(status().isForbidden());

                verify(userService, never()).registerUser(any(User.class));
        }

        // --- Browser-facing error states ---

        @Test
        void missingPagesRenderHtmlErrorViewForBrowsers() throws Exception {
                mockMvc.perform(get("/no-such-page")
                                .with(user("nora@example.com").roles("CUSTOMER"))
                                .accept(MediaType.TEXT_HTML))
                                .andExpect(status().isNotFound())
                                .andExpect(view().name("error/404"));
        }

        @Test
        void missingPagesStillReturnProblemDetailForApiClients() throws Exception {
                mockMvc.perform(get("/no-such-page")
                                .with(user("nora@example.com").roles("CUSTOMER"))
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isNotFound())
                                .andExpect(content().contentTypeCompatibleWith(
                                                MediaType.APPLICATION_PROBLEM_JSON));
        }
}
