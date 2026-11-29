package mn.icode.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import mn.icode.dto.DashboardSummary;
import mn.icode.entity.Address;
import mn.icode.entity.Cart;
import mn.icode.entity.CartItem;
import mn.icode.entity.Category;
import mn.icode.entity.Order;
import mn.icode.entity.Product;
import mn.icode.entity.User;
import mn.icode.model.OrderStatus;
import mn.icode.model.ReviewStatus;
import mn.icode.model.Role;
import mn.icode.repository.AddressRepository;
import mn.icode.repository.CartItemRepository;
import mn.icode.repository.CartRepository;
import mn.icode.repository.OrderRepository;
import mn.icode.repository.ReviewRepository;
import mn.icode.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CartRepository cartRepository;

    @Mock
    private CartItemRepository cartItemRepository;

    @Mock
    private AddressRepository addressRepository;

    @Mock
    private ReviewRepository reviewRepository;

    @InjectMocks
    private DashboardService dashboardService;

    private User customer;

    @BeforeEach
    void setUp() {
        customer = new User();
        customer.setFirstName("Nora");
        customer.setLastName("Customer");
        customer.setEmail("nora@example.com");
        customer.setPassword("secret");
        customer.setRole(Role.CUSTOMER);
        customer.setEnabled(true);
        ReflectionTestUtils.setField(customer, "id", 10L);
    }

    @Test
    void getSummary_emptyCustomer_returnsEmptyMetrics() {
        when(userRepository.findByEmail("nora@example.com")).thenReturn(Optional.of(customer));
        when(orderRepository.findByUserIdOrderByCreatedAtDescIdDesc(eq(10L), any()))
                .thenReturn(new PageImpl<>(List.of()));
        when(orderRepository.countOrdersByStatusForUser(10L)).thenReturn(List.of());
        when(cartRepository.findByUserId(10L)).thenReturn(Optional.empty());
        when(addressRepository.findByUserIdAndDefaultAddressTrue(10L)).thenReturn(Optional.empty());
        when(reviewRepository.countByCustomerGroupByStatus(10L)).thenReturn(List.of());
        when(reviewRepository.findProductIdsByCustomerId(10L)).thenReturn(List.of());
        when(orderRepository.findDeliveredProductsForUser(10L)).thenReturn(List.of());

        DashboardSummary summary = dashboardService.getSummary("nora@example.com");

        assertTrue(summary.recentOrders().isEmpty());
        assertEquals(5, summary.orderStatusCounts().size());
        assertTrue(summary.orderStatusCounts().stream().allMatch(c -> c.count() == 0));
        assertEquals(0, summary.cartSummary().itemCount());
        assertEquals(0, summary.cartSummary().totalQuantity());
        assertEquals(0, summary.cartSummary().subtotal().compareTo(BigDecimal.ZERO));
        assertNull(summary.defaultAddress());
        assertEquals(0, summary.reviewSummary().totalReviews());
        assertEquals(0, summary.reviewSummary().approvedCount());
        assertEquals(0, summary.reviewSummary().pendingCount());
        assertEquals(0, summary.reviewSummary().rejectedCount());
        assertTrue(summary.reviewOpportunities().isEmpty());
    }

    @Test
    void getSummary_adminRole_throwsAccessDenied() {
        customer.setRole(Role.ADMIN);
        when(userRepository.findByEmail("nora@example.com")).thenReturn(Optional.of(customer));

        assertThrows(AccessDeniedException.class, () -> dashboardService.getSummary("nora@example.com"));

        verifyNoInteractions(orderRepository, cartRepository, cartItemRepository,
                addressRepository, reviewRepository);
    }

    @Test
    void getSummary_disabledCustomer_throwsAccessDenied() {
        customer.setEnabled(false);
        when(userRepository.findByEmail("nora@example.com")).thenReturn(Optional.of(customer));

        assertThrows(AccessDeniedException.class, () -> dashboardService.getSummary("nora@example.com"));

        verifyNoInteractions(orderRepository, cartRepository, cartItemRepository,
                addressRepository, reviewRepository);
    }

    @Test
    void getSummary_missingCustomer_throwsAccessDenied() {
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> dashboardService.getSummary("ghost@example.com"));

        verifyNoInteractions(orderRepository, cartRepository, cartItemRepository,
                addressRepository, reviewRepository);
    }

    @Test
    void getSummary_scopesEveryQueryToResolvedCustomerId() {
        when(userRepository.findByEmail("nora@example.com")).thenReturn(Optional.of(customer));
        when(orderRepository.findByUserIdOrderByCreatedAtDescIdDesc(eq(10L), any()))
                .thenReturn(new PageImpl<>(List.of()));
        when(orderRepository.countOrdersByStatusForUser(10L)).thenReturn(List.of());
        when(cartRepository.findByUserId(10L)).thenReturn(Optional.empty());
        when(addressRepository.findByUserIdAndDefaultAddressTrue(10L)).thenReturn(Optional.empty());
        when(reviewRepository.countByCustomerGroupByStatus(10L)).thenReturn(List.of());
        when(reviewRepository.findProductIdsByCustomerId(10L)).thenReturn(List.of());
        when(orderRepository.findDeliveredProductsForUser(10L)).thenReturn(List.of());

        dashboardService.getSummary("nora@example.com");

        verify(orderRepository).findByUserIdOrderByCreatedAtDescIdDesc(eq(10L), any());
        verify(orderRepository).countOrdersByStatusForUser(10L);
        verify(cartRepository).findByUserId(10L);
        verify(addressRepository).findByUserIdAndDefaultAddressTrue(10L);
        verify(reviewRepository).countByCustomerGroupByStatus(10L);
        verify(reviewRepository).findProductIdsByCustomerId(10L);
        verify(orderRepository).findDeliveredProductsForUser(10L);
    }

    @Test
    void getSummary_populatedCustomer_buildsEveryMetric() {
        when(userRepository.findByEmail("nora@example.com")).thenReturn(Optional.of(customer));

        // Recent order
        Order order = new Order();
        order.setUser(customer);
        order.setStatus(OrderStatus.DELIVERED);
        ReflectionTestUtils.setField(order, "id", 100L);
        ReflectionTestUtils.setField(order, "createdAt", Instant.parse("2026-11-20T10:00:00Z"));
        ReflectionTestUtils.setField(order, "total", new BigDecimal("99.50"));
        when(orderRepository.findByUserIdOrderByCreatedAtDescIdDesc(eq(10L), any()))
                .thenReturn(new PageImpl<>(List.of(order), PageRequest.of(0, 5), 1));

        // Status counts
        when(orderRepository.countOrdersByStatusForUser(10L))
                .thenReturn(List.of(
                        new Object[] { OrderStatus.DELIVERED, 2L },
                        new Object[] { OrderStatus.PENDING, 1L }));

        // Cart with two items
        Cart cart = new Cart(customer);
        Product pen = new Product(new Category("Stationery"), "Pen", "d",
                new BigDecimal("10.00"), 5, true);
        Product notebook = new Product(new Category("Stationery"), "Notebook", "d",
                new BigDecimal("20.00"), 5, true);
        CartItem penItem = new CartItem();
        penItem.setCart(cart);
        penItem.setProduct(pen);
        penItem.setQuantity(2);
        CartItem notebookItem = new CartItem();
        notebookItem.setCart(cart);
        notebookItem.setProduct(notebook);
        notebookItem.setQuantity(1);
        when(cartRepository.findByUserId(10L)).thenReturn(Optional.of(cart));
        when(cartItemRepository.findByCartOrderByIdAsc(cart))
                .thenReturn(List.of(penItem, notebookItem));

        // Default address
        Address address = new Address();
        address.setUser(customer);
        address.setTitle("Home");
        address.setCity("Ulaanbaatar");
        address.setDistrict("Sukhbaatar");
        address.setAddressLine("Peace Ave 1");
        address.setPhone("99112233");
        address.setDefaultAddress(true);
        when(addressRepository.findByUserIdAndDefaultAddressTrue(10L)).thenReturn(Optional.of(address));

        // Review summary
        when(reviewRepository.countByCustomerGroupByStatus(10L))
                .thenReturn(List.of(
                        new Object[] { ReviewStatus.APPROVED, 1L },
                        new Object[] { ReviewStatus.PENDING, 2L }));

        // Reviewed products and delivered products (pen reviewed, notebook not)
        when(reviewRepository.findProductIdsByCustomerId(10L)).thenReturn(List.of(20L));
        when(orderRepository.findDeliveredProductsForUser(10L))
                .thenReturn(List.of(
                        new Object[] { 20L, "Pen" },
                        new Object[] { 21L, "Notebook" }));

        DashboardSummary summary = dashboardService.getSummary("nora@example.com");

        // Recent orders
        assertEquals(1, summary.recentOrders().size());
        assertEquals(100L, summary.recentOrders().get(0).id());
        assertEquals("DELIVERED", summary.recentOrders().get(0).status());
        assertEquals(0, summary.recentOrders().get(0).total().compareTo(new BigDecimal("99.50")));

        // Status counts are complete and zero-padded
        assertEquals(5, summary.orderStatusCounts().size());
        assertEquals(2L, countFor(summary, "DELIVERED"));
        assertEquals(1L, countFor(summary, "PENDING"));
        assertEquals(0L, countFor(summary, "CONFIRMED"));
        assertEquals(0L, countFor(summary, "SHIPPED"));
        assertEquals(0L, countFor(summary, "CANCELLED"));

        // Cart summary
        assertEquals(2, summary.cartSummary().itemCount());
        assertEquals(3, summary.cartSummary().totalQuantity());
        assertEquals(0, summary.cartSummary().subtotal().compareTo(new BigDecimal("40.00")));

        // Default address
        assertEquals("Home", summary.defaultAddress().getTitle());
        assertEquals("Ulaanbaatar", summary.defaultAddress().getCity());

        // Review summary
        assertEquals(3, summary.reviewSummary().totalReviews());
        assertEquals(1, summary.reviewSummary().approvedCount());
        assertEquals(2, summary.reviewSummary().pendingCount());
        assertEquals(0, summary.reviewSummary().rejectedCount());

        // Review opportunities exclude the already reviewed pen
        assertEquals(1, summary.reviewOpportunities().size());
        assertEquals(21L, summary.reviewOpportunities().get(0).productId());
        assertEquals("Notebook", summary.reviewOpportunities().get(0).productName());
    }

    private long countFor(DashboardSummary summary, String status) {
        return summary.orderStatusCounts().stream()
                .filter(c -> c.status().equals(status))
                .mapToLong(c -> c.count())
                .findFirst()
                .orElseThrow();
    }
}
