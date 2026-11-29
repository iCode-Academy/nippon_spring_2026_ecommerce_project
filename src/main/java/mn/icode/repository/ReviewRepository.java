package mn.icode.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import mn.icode.entity.Review;
import mn.icode.model.ReviewStatus;

public interface ReviewRepository extends JpaRepository<Review, Long> {

        long countByProductIdAndModerationStatus(Long productId, ReviewStatus moderationStatus);

        @Query("select avg(r.rating) from Review r " +
                        "where r.product.id = :productId and r.moderationStatus = :moderationStatus")
        Double averageRatingByProductIdAndModerationStatus(
                        @Param("productId") Long productId,
                        @Param("moderationStatus") ReviewStatus moderationStatus);

        @EntityGraph(attributePaths = "customer")
        List<Review> findByProductIdAndModerationStatusOrderByCreatedAtDescIdDesc(
                        Long productId, ReviewStatus moderationStatus);

        @EntityGraph(attributePaths = "customer")
        Optional<Review> findByCustomerIdAndProductId(Long customerId, Long productId);

        boolean existsByCustomerIdAndProductId(Long customerId, Long productId);

        @EntityGraph(attributePaths = { "customer", "product" })
        Page<Review> findByModerationStatusOrderByCreatedAtDescIdDesc(
                        ReviewStatus moderationStatus, Pageable pageable);

        @EntityGraph(attributePaths = { "customer", "product" })
        Page<Review> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

        /**
         * Count of the given customer's reviews grouped by moderation status.
         * Returns rows of {@code [ReviewStatus, Long]} for each status present.
         */
        @Query("""
                select r.moderationStatus, count(r)
                from Review r
                where r.customer.id = :customerId
                group by r.moderationStatus
        """)
        List<Object[]> countByCustomerGroupByStatus(@Param("customerId") Long customerId);

        /** Product ids the given customer has already reviewed. */
        @Query("select r.product.id from Review r where r.customer.id = :customerId")
        List<Long> findProductIdsByCustomerId(@Param("customerId") Long customerId);
}
