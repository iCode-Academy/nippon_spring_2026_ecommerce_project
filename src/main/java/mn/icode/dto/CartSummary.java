package mn.icode.dto;

import java.math.BigDecimal;

/**
 * High-level summary of the authenticated customer's active cart: how many
 * distinct line items it holds, the total number of units, and the subtotal
 * calculated from current product prices (matching {@code CartService}).
 */
public record CartSummary(
        int itemCount,
        int totalQuantity,
        BigDecimal subtotal) {
}
