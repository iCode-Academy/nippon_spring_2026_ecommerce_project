
package mn.icode.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import mn.icode.entity.Order;
import mn.icode.entity.Review;
import mn.icode.model.OrderStatus;
import mn.icode.model.Role;
import mn.icode.repository.OrderRepository;
import mn.icode.repository.ProductRepository;
import mn.icode.repository.ReviewRepository;
import mn.icode.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AdminAnalyticsServiceTest {

    @Mock
    UserRepository userRepository;

    @Mock
    OrderRepository orderRepository;

    @Mock
    ProductRepository productRepository;

    @Mock
    ReviewRepository reviewRepository;

    @Test
    void dashboardReturnsAllAnalyticsAndIncludesZeroOrderStatuses() {

        when(userRepository.countByRole(Role.CUSTOMER)).thenReturn(12L);
        when(orderRepository.count()).thenReturn(8L);

        when(productRepository.count()).thenReturn(20L);
        when(productRepository.countByActiveTrue()).thenReturn(15L);
        when(productRepository.countByActiveFalse()).thenReturn(5L);
        when(productRepository.countByStockQuantityLessThanEqual(5)).thenReturn(3L);

        when(orderRepository.calculateTotalRevenue())
                .thenReturn(new BigDecimal("1250.50"));

        when(orderRepository.countAllOrdersByStatus())
                .thenReturn(List.of(
                        new Object[] { OrderStatus.PENDING, 2L },
                        new Object[] { OrderStatus.DELIVERED, 4L },
                        new Object[] { OrderStatus.CANCELLED, 2L }
                ));

        List<Order> recentOrders = List.of(mock(Order.class));
        when(orderRepository.findTop5ByOrderByCreatedAtDescIdDesc())
                .thenReturn(recentOrders);

        List<Review> recentReviews = List.of(mock(Review.class));
        when(reviewRepository.findAllByOrderByCreatedAtDescIdDesc(
                PageRequest.of(0, 5)))
                .thenReturn(new PageImpl<>(recentReviews));

        AdminAnalyticsService service = new AdminAnalyticsService(
                orderRepository,
                productRepository,
                reviewRepository,
                userRepository
        );

        Map<String, Object> result = service.getDashboardAnalytics();

        assertEquals(12L, result.get("customerCount"));
        assertEquals(8L, result.get("orderCount"));
        assertEquals(20L, result.get("productCount"));
        assertEquals(15L, result.get("activeProductCount"));
        assertEquals(5L, result.get("inactiveProductCount"));
        assertEquals(3L, result.get("lowStockProductCount"));
        assertEquals(5, result.get("lowStockThreshold"));
        assertEquals(new BigDecimal("1250.50"), result.get("totalRevenue"));

        @SuppressWarnings("unchecked")
        Map<OrderStatus, Long> statusCounts =
                (Map<OrderStatus, Long>) result.get("ordersByStatus");

        assertEquals(2L, statusCounts.get(OrderStatus.PENDING));
        assertEquals(4L, statusCounts.get(OrderStatus.DELIVERED));
        assertEquals(2L, statusCounts.get(OrderStatus.CANCELLED));
        assertEquals(0L, statusCounts.get(OrderStatus.CONFIRMED));
        assertEquals(0L, statusCounts.get(OrderStatus.SHIPPED));

        assertEquals(recentOrders, result.get("recentOrders"));
        assertEquals(recentReviews, result.get("recentReviews"));

        verify(userRepository).countByRole(Role.CUSTOMER);
        verify(orderRepository).calculateTotalRevenue();
    }

    @Test
    void dashboardHandlesEmptyDatabase() {

        when(userRepository.countByRole(Role.CUSTOMER)).thenReturn(0L);
        when(orderRepository.count()).thenReturn(0L);

        when(productRepository.count()).thenReturn(0L);
        when(productRepository.countByActiveTrue()).thenReturn(0L);
        when(productRepository.countByActiveFalse()).thenReturn(0L);
        when(productRepository.countByStockQuantityLessThanEqual(5)).thenReturn(0L);

        when(orderRepository.calculateTotalRevenue()).thenReturn(BigDecimal.ZERO);
        when(orderRepository.countAllOrdersByStatus()).thenReturn(List.of());
        when(orderRepository.findTop5ByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());

        when(reviewRepository.findAllByOrderByCreatedAtDescIdDesc(
                PageRequest.of(0, 5)))
                .thenReturn(new PageImpl<>(List.of()));

        AdminAnalyticsService service = new AdminAnalyticsService(
                orderRepository,
                productRepository,
                reviewRepository,
                userRepository
        );

        Map<String, Object> result = service.getDashboardAnalytics();

        assertEquals(0L, result.get("customerCount"));
        assertEquals(0L, result.get("orderCount"));
        assertEquals(0L, result.get("productCount"));
        assertEquals(BigDecimal.ZERO, result.get("totalRevenue"));
        assertTrue(((List<?>) result.get("recentOrders")).isEmpty());
        assertTrue(((List<?>) result.get("recentReviews")).isEmpty());

        @SuppressWarnings("unchecked")
        Map<OrderStatus, Long> statusCounts =
                (Map<OrderStatus, Long>) result.get("ordersByStatus");

        for (OrderStatus status : OrderStatus.values()) {
            assertEquals(0L, statusCounts.get(status));
        }
    }
}
