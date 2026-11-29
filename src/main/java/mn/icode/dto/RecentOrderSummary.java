package mn.icode.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Lightweight view of one of the authenticated customer's most recent orders,
 * used by the customer activity dashboard. Read exclusively from stored order
 * snapshots so later product edits never change what is displayed.
 */
public record RecentOrderSummary(
        Long id,
        Instant createdAt,
        String status,
        BigDecimal total) {
}
