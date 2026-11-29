package mn.icode.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import mn.icode.dto.AddressResponse;
import mn.icode.dto.CartSummary;
import mn.icode.dto.CustomerReviewSummary;
import mn.icode.dto.DashboardSummary;
import mn.icode.dto.OrderStatusCount;
import mn.icode.dto.RecentOrderSummary;
import mn.icode.dto.ReviewOpportunity;
import mn.icode.entity.Cart;
import mn.icode.entity.CartItem;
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

/**
 * Aggregates the authenticated customer's marketplace activity for the
 * dashboard. Every query is strictly scoped to the resolved customer's id so
 * a customer can never observe another customer's orders, cart, addresses, or
 * reviews.
 */
@Service
public class DashboardService {

    private static final int RECENT_ORDER_LIMIT = 5;

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final AddressRepository addressRepository;
    private final ReviewRepository reviewRepository;

    public DashboardService(UserRepository userRepository,
                            OrderRepository orderRepository,
                            CartRepository cartRepository,
                            CartItemRepository cartItemRepository,
                            AddressRepository addressRepository,
                            ReviewRepository reviewRepository) {
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.addressRepository = addressRepository;
        this.reviewRepository = reviewRepository;
    }

    /**
     * Build the summary for the customer identified by {@code email}. The email
     * must come from the authenticated principal; it is never read from the
     * request body or a query parameter.
     */
    @Transactional(readOnly = true)
    public DashboardSummary getSummary(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new AccessDeniedException("Customer account not found"));
        if (!user.isEnabled() || user.getRole() != Role.CUSTOMER) {
            throw new AccessDeniedException("Customer account is inactive");
        }

        Long userId = user.getId();

        return new DashboardSummary(
                loadRecentOrders(userId),
                loadOrderStatusCounts(userId),
                loadCartSummary(userId),
                loadDefaultAddress(userId),
                loadReviewSummary(userId),
                loadReviewOpportunities(userId));
    }

    private List<RecentOrderSummary> loadRecentOrders(Long userId) {
        return orderRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(0, RECENT_ORDER_LIMIT))
                .getContent()
                .stream()
                .map(order -> new RecentOrderSummary(
                        order.getId(),
                        order.getCreatedAt(),
                        order.getStatus().name(),
                        order.getTotal()))
                .toList();
    }

    private List<OrderStatusCount> loadOrderStatusCounts(Long userId) {
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        orderRepository.countOrdersByStatusForUser(userId)
                .forEach(row -> counts.put((OrderStatus) row[0], (Long) row[1]));

        List<OrderStatusCount> result = new ArrayList<>(OrderStatus.values().length);
        for (OrderStatus status : OrderStatus.values()) {
            result.add(new OrderStatusCount(status.name(), counts.getOrDefault(status, 0L)));
        }
        return result;
    }

    private CartSummary loadCartSummary(Long userId) {
        return cartRepository.findByUserId(userId)
                .map(this::toCartSummary)
                .orElse(new CartSummary(0, 0, BigDecimal.ZERO));
    }

    private CartSummary toCartSummary(Cart cart) {
        List<CartItem> items = cartItemRepository.findByCartOrderByIdAsc(cart);
        int totalQuantity = items.stream()
                .mapToInt(item -> item.getQuantity() == null ? 0 : item.getQuantity())
                .sum();
        BigDecimal subtotal = items.stream()
                .map(item -> item.getProduct().getPrice()
                        .multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CartSummary(items.size(), totalQuantity, subtotal);
    }

    private AddressResponse loadDefaultAddress(Long userId) {
        return addressRepository.findByUserIdAndDefaultAddressTrue(userId)
                .map(address -> new AddressResponse(
                        address.getId(),
                        address.getTitle(),
                        address.getCity(),
                        address.getDistrict(),
                        address.getAddressLine(),
                        address.getPhone(),
                        address.getDefaultAddress()))
                .orElse(null);
    }

    private CustomerReviewSummary loadReviewSummary(Long userId) {
        Map<ReviewStatus, Long> counts = new EnumMap<>(ReviewStatus.class);
        reviewRepository.countByCustomerGroupByStatus(userId)
                .forEach(row -> counts.put((ReviewStatus) row[0], (Long) row[1]));

        long approved = counts.getOrDefault(ReviewStatus.APPROVED, 0L);
        long pending = counts.getOrDefault(ReviewStatus.PENDING, 0L);
        long rejected = counts.getOrDefault(ReviewStatus.REJECTED, 0L);
        return new CustomerReviewSummary(approved + pending + rejected, approved, pending, rejected);
    }

    private List<ReviewOpportunity> loadReviewOpportunities(Long userId) {
        Set<Long> reviewedProductIds = reviewRepository.findProductIdsByCustomerId(userId)
                .stream()
                .collect(Collectors.toSet());

        Map<Long, String> deliveredProducts = new LinkedHashMap<>();
        orderRepository.findDeliveredProductsForUser(userId)
                .forEach(row -> deliveredProducts.putIfAbsent((Long) row[0], (String) row[1]));

        return deliveredProducts.entrySet().stream()
                .filter(entry -> !reviewedProductIds.contains(entry.getKey()))
                .map(entry -> new ReviewOpportunity(entry.getKey(), entry.getValue()))
                .toList();
    }
}
