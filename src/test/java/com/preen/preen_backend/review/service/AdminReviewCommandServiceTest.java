package com.preen.preen_backend.review.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;
import com.preen.preen_backend.review.dto.ReviewHideResponse;
import com.preen.preen_backend.review.entity.Review;
import com.preen.preen_backend.review.entity.Review.ReviewStatus;
import com.preen.preen_backend.review.exception.ReviewErrorCode;
import com.preen.preen_backend.review.repository.ReviewRepository;

/** 관리자 리뷰 숨김(AdminReviewCommandService) 단위 테스트 */
class AdminReviewCommandServiceTest {

    private static final AuthenticatedUser ADMIN = new AuthenticatedUser(1L, UserRole.ADMIN, "s1");
    private static final AuthenticatedUser GUEST = new AuthenticatedUser(2L, UserRole.GUEST, "s2");

    private final ReviewRepository reviewRepository = mock(ReviewRepository.class);
    private final AdminReviewCommandService service = new AdminReviewCommandService(reviewRepository);

    @Test
    @DisplayName("리뷰를 HIDDEN으로 바꾸고 리뷰 ID와 상태를 반환한다")
    void hidesReview() {
        Review review = Review.create(10L, 20L, 30L, 5, "track");
        ReflectionTestUtils.setField(review, "id", 7L);
        when(reviewRepository.findById(7L)).thenReturn(Optional.of(review));

        ReviewHideResponse response = service.hide(ADMIN, 7L);

        assertEquals(7L, response.reviewId());
        assertEquals(ReviewStatus.HIDDEN, response.status());
        assertEquals(ReviewStatus.HIDDEN, review.getStatus());
    }

    @Test
    @DisplayName("없는 리뷰면 REVIEW_NOT_FOUND")
    void notFound() {
        when(reviewRepository.findById(99L)).thenReturn(Optional.empty());

        BusinessException exception = assertThrows(BusinessException.class, () -> service.hide(ADMIN, 99L));

        assertEquals(ReviewErrorCode.REVIEW_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    @DisplayName("ADMIN이 아니면 ADMIN_ONLY 오류를 던지고 리뷰를 조회하지 않는다")
    void rejectsNonAdmin() {
        BusinessException exception = assertThrows(BusinessException.class, () -> service.hide(GUEST, 7L));

        assertEquals(ReviewErrorCode.ADMIN_ONLY, exception.getErrorCode());
        verifyNoInteractions(reviewRepository);
    }
}
