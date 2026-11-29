package mn.icode.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import mn.icode.dto.ReviewResponse;
import mn.icode.entity.Review;
import mn.icode.exception.ConflictException;
import mn.icode.exception.ResourceNotFoundException;
import mn.icode.model.ReviewStatus;
import mn.icode.repository.ReviewRepository;

@Service
public class AdminReviewService {

    private final ReviewRepository reviews;

    public AdminReviewService(ReviewRepository reviews) {
        this.reviews = reviews;
    }

    @Transactional(readOnly = true)
    public Page<ReviewResponse> list(ReviewStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "page must be non-negative and size must be between 1 and 100");
        }

        PageRequest pageable = PageRequest.of(
                page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));

        Page<Review> result = status == null
                ? reviews.findAllByOrderByCreatedAtDescIdDesc(pageable)
                : reviews.findByModerationStatusOrderByCreatedAtDescIdDesc(status, pageable);

        return result.map(ReviewResponse::from);
    }

    @Transactional(readOnly = true)
    public ReviewResponse detail(Long id) {
        Review review = reviews.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found"));

        return ReviewResponse.from(review);
    }
    @Transactional
public ReviewResponse publish(Long id) {
    Review review = reviews.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Review not found"));

    if (review.getModerationStatus() == ReviewStatus.APPROVED) {
        throw new ConflictException("Review is already published");
    }

    review.moderate(ReviewStatus.APPROVED);
    return ReviewResponse.from(review);
}

@Transactional
public ReviewResponse hide(Long id) {
    Review review = reviews.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Review not found"));

    if (review.getModerationStatus() == ReviewStatus.REJECTED) {
        throw new ConflictException("Review is already hidden");
    }

    review.moderate(ReviewStatus.REJECTED);
    return ReviewResponse.from(review);
}
}