package mn.icode.service;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import mn.icode.entity.Order;
import mn.icode.entity.Review;
import mn.icode.model.OrderStatus;
import mn.icode.model.Role;
import mn.icode.repository.OrderRepository;
import mn.icode.repository.ProductRepository;
import mn.icode.repository.ReviewRepository;
import mn.icode.repository.UserRepository;

@Service 
@Transactional(readOnly = true)
public class AdminAnalyticsService {
    
    private static final int LOW_STOCK_THRESHOLD = 5;
    private static final int RECENT_ITEMS_LIMIT = 5;

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final ReviewRepository reviewRepository;

    public AdminAnalyticsService(OrderRepository orderRepository, ProductRepository productRepository, ReviewRepository reviewRepository, UserRepository userRepository) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
    }

    public Map<String, Object> getDashboardAnalytics() {

        Map<String, Object> analytics = new HashMap<>();

        // Customer and order counts
        analytics.put("customerCount",
                userRepository.countByRole(Role.CUSTOMER));

        analytics.put("orderCount",
                orderRepository.count());

        // Product inventory
        analytics.put("productCount",
                productRepository.count());

        analytics.put("activeProductCount",
                productRepository.countByActiveTrue());

        analytics.put("inactiveProductCount",
                productRepository.countByActiveFalse());

        analytics.put("lowStockProductCount",
                productRepository.countByStockQuantityLessThanEqual(
                        LOW_STOCK_THRESHOLD));

        analytics.put("lowStockThreshold", LOW_STOCK_THRESHOLD);

        // Revenue excludes cancelled orders
        BigDecimal revenue = orderRepository.calculateTotalRevenue();

        analytics.put("totalRevenue",
                revenue != null ? revenue : BigDecimal.ZERO);

        // Include every order status, even when its count is zero
        Map<OrderStatus, Long> ordersByStatus =
                new EnumMap<>(OrderStatus.class);

        for (OrderStatus status : OrderStatus.values()) {
            ordersByStatus.put(status, 0L);
        }

        for (Object[] result : orderRepository.countAllOrdersByStatus()) {
            OrderStatus status = (OrderStatus) result[0];
            Long count = (Long) result[1];
            ordersByStatus.put(status, count);
        }

        analytics.put("ordersByStatus", ordersByStatus);

        // Recent orders
        List<Order> recentOrders =
                orderRepository.findTop5ByOrderByCreatedAtDescIdDesc();

        analytics.put("recentOrders", recentOrders);

        // Recent reviews, including their moderation statuses
        List<Review> recentReviews = reviewRepository
                .findAllByOrderByCreatedAtDescIdDesc(
                        PageRequest.of(0, RECENT_ITEMS_LIMIT))
                .getContent();

        analytics.put("recentReviews", recentReviews);

        return analytics;
    }

}
