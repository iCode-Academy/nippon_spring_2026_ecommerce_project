package mn.icode.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import mn.icode.config.SecurityConfig;
import mn.icode.controller.AdminReviewApiController;
import mn.icode.dto.ReviewResponse;
import mn.icode.exception.ConflictException;
import mn.icode.model.ReviewStatus;
import mn.icode.service.AdminReviewService;

@WebMvcTest(AdminReviewApiController.class)
@Import({SecurityConfig.class, ServletWebSecurityAutoConfiguration.class})
class AdminReviewApiContractTest {
    @Autowired MockMvc mvc;
    @MockitoBean AdminReviewService reviews;

    private static ReviewResponse review(String status) {
        return new ReviewResponse(3L, 10L, 2L, "Nora T.", 5, "Great mouse", status,
                LocalDateTime.parse("2026-11-27T10:00:00"));
    }

    @Test
    void filteredPageExposesDocumentedReviewFields() throws Exception {
        when(reviews.list(ReviewStatus.PENDING, 0, 20)).thenReturn(new PageImpl<>(
                List.of(review("PENDING")), PageRequest.of(0, 20), 1));

        mvc.perform(get("/api/admin/reviews?status=PENDING&page=0&size=20")
                        .with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(3))
                .andExpect(jsonPath("$.content[0].productId").value(10))
                .andExpect(jsonPath("$.content[0].customerId").value(2))
                .andExpect(jsonPath("$.content[0].authorName").value("Nora T."))
                .andExpect(jsonPath("$.content[0].rating").value(5))
                .andExpect(jsonPath("$.content[0].comment").value("Great mouse"))
                .andExpect(jsonPath("$.content[0].moderationStatus").value("PENDING"))
                .andExpect(jsonPath("$.content[0].createdAt").value("2026-11-27T10:00:00"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void emptyReviewPageHasEmptyContent() throws Exception {
        when(reviews.list(null, 0, 20)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mvc.perform(get("/api/admin/reviews").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void detailAndModerationReturnReviewResponse() throws Exception {
        when(reviews.detail(3L)).thenReturn(review("PENDING"));
        when(reviews.publish(3L)).thenReturn(review("APPROVED"));
        when(reviews.hide(3L)).thenReturn(review("REJECTED"));

        mvc.perform(get("/api/admin/reviews/3").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.moderationStatus").value("PENDING"));
        mvc.perform(patch("/api/admin/reviews/3/publish").with(csrf())
                        .with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.moderationStatus").value("APPROVED"));
        mvc.perform(patch("/api/admin/reviews/3/hide").with(csrf())
                        .with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.moderationStatus").value("REJECTED"));
    }

    @Test
    void repeatedModerationUsesConflictProblemDetail() throws Exception {
        when(reviews.publish(3L)).thenThrow(new ConflictException("Review is already published"));
        mvc.perform(patch("/api/admin/reviews/3/publish").with(csrf())
                        .with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void anonymousAndWrongRoleCannotReadAndMissingCsrfCannotMutate() throws Exception {
        mvc.perform(get("/api/admin/reviews")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/api/admin/reviews").with(user("customer").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/admin/reviews/3/publish")
                        .with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(reviews);
    }
}
