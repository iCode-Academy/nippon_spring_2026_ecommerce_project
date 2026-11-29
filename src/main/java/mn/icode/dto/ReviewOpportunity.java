package mn.icode.dto;

/**
 * A product from a delivered order that the authenticated customer has not
 * reviewed yet. Links the dashboard to the product detail page where the
 * customer can write a review.
 */
public record ReviewOpportunity(
        Long productId,
        String productName) {
}
