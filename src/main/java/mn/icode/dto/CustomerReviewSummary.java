package mn.icode.dto;

/**
 * Count of the authenticated customer's submitted reviews grouped by their
 * moderation state. {@code totalReviews} always equals the sum of the three
 * individual buckets.
 */
public record CustomerReviewSummary(
        long totalReviews,
        long approvedCount,
        long pendingCount,
        long rejectedCount) {
}
