package mn.icode.controller;

import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import mn.icode.dto.ReviewResponse;
import mn.icode.model.ReviewStatus;
import mn.icode.service.AdminReviewService;

@RestController
@RequestMapping("/api/admin/reviews")
public class AdminReviewApiController {

    private final AdminReviewService reviews;

    public AdminReviewApiController(AdminReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping
    public Page<ReviewResponse> list(
            @RequestParam(required = false) ReviewStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reviews.list(status, page, size);
    }

    @GetMapping("/{id}")
    public ReviewResponse detail(@PathVariable Long id) {
        return reviews.detail(id);
    }

    @PatchMapping("/{id}/publish")
    public ReviewResponse publish(@PathVariable Long id) {
        return reviews.publish(id);
    }

    @PatchMapping("/{id}/hide")
    public ReviewResponse hide(@PathVariable Long id) {
        return reviews.hide(id);
    }
}