package mn.icode.dto;

import java.util.List;

/**
 * Aggregate view of the authenticated customer's marketplace activity,
 * strictly scoped to the currently signed-in customer. Every nested list and
 * count is derived from queries keyed on that customer's id; nothing here is
 * ever resolved from a client-supplied identifier.
 *
 * @param recentOrders        the customer's latest orders (newest first)
 * @param orderStatusCounts   order count grouped by status, one entry per status
 * @param cartSummary         current cart item count, unit count and subtotal
 * @param defaultAddress      the customer's default address, or {@code null}
 * @param reviewSummary       submitted-review counts grouped by moderation state
 * @param reviewOpportunities delivered products the customer has not reviewed yet
 */
public record DashboardSummary(
        List<RecentOrderSummary> recentOrders,
        List<OrderStatusCount> orderStatusCounts,
        CartSummary cartSummary,
        AddressResponse defaultAddress,
        CustomerReviewSummary reviewSummary,
        List<ReviewOpportunity> reviewOpportunities) {
}
