
package mn.icode.controller;

import java.util.List;

import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import mn.icode.model.ReviewStatus;
import mn.icode.service.AdminReviewService;

@Controller
@RequestMapping("/admin/reviews")
public class AdminReviewPageController {

    private final AdminReviewService reviews;

    public AdminReviewPageController(AdminReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping
    public String list(
            @RequestParam(required = false) ReviewStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Model model) {

        try {
            model.addAttribute("page", reviews.list(status, page, size));
        } catch (IllegalArgumentException e) {
            model.addAttribute("page", new PageImpl<>(List.of()));
            model.addAttribute("filterError", e.getMessage());
        }

        model.addAttribute("statuses", ReviewStatus.values());
        model.addAttribute("status", status);

        return "admin/reviews";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("review", reviews.detail(id));
        return "admin/review-detail";
    }
}
