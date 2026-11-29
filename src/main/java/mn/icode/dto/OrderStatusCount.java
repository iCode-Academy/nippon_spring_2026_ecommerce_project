package mn.icode.dto;

/**
 * A single bucket in the authenticated customer's order status breakdown.
 * The dashboard always emits one entry per {@code OrderStatus} value so the
 * UI can render a complete, stable breakdown even when a count is zero.
 */
public record OrderStatusCount(
        String status,
        long count) {
}
