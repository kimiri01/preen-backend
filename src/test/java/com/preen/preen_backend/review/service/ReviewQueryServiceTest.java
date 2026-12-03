package com.preen.preen_backend.review.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.accommodation.service.AccommodationCardQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.review.dto.ReviewListResponse;
import com.preen.preen_backend.review.entity.Review;
import com.preen.preen_backend.review.entity.Review.ReviewStatus;
import com.preen.preen_backend.review.exception.ReviewErrorCode;
import com.preen.preen_backend.review.repository.RatingSummary;
import com.preen.preen_backend.review.repository.ReviewRepository;
import com.preen.preen_backend.review.repository.ReviewerRepository;
import com.preen.preen_backend.review.repository.ReviewerRepository.Reviewer;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** 숙소 리뷰 목록(ReviewQueryService) 단위 테스트 */
class ReviewQueryServiceTest {

    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final ReviewerRepository reviewers = mock(ReviewerRepository.class);
    private final AccommodationCardQueryService accommodationCardQueryService =
            mock(AccommodationCardQueryService.class);
    private final ReviewQueryService service =
            new ReviewQueryService(reviews, reviewers, accommodationCardQueryService);

    @Test
    @DisplayName("평균 별점은 소수 첫째 자리로 반올림하고, 작성자 이름은 가리고, 탈퇴 회원은 '탈퇴한 회원'으로 보여 준다")
    void getReviewsWithSummaryAndMaskedNames() {
        when(accommodationCardQueryService.isListed(7L)).thenReturn(true);
        when(reviews.summarizeRating(7L, ReviewStatus.VISIBLE)).thenReturn(new RatingSummary(4.25, 3L));
        Pageable pageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "id"));
        Page<Review> page = new PageImpl<>(List.of(
                Review.create(30L, 7L, 1L, 5, "trackA"),
                Review.create(20L, 7L, 2L, 4, "trackB"),
                Review.create(10L, 7L, 1L, 4, "trackC")), pageable, 3);
        when(reviews.findByAccommodationIdAndStatus(eq(7L), eq(ReviewStatus.VISIBLE), any())).thenReturn(page);
        when(reviewers.findByUserIds(List.of(1L, 2L))).thenReturn(Map.of(
                1L, new Reviewer(1L, "홍길동", false),
                2L, new Reviewer(2L, "김수", true)));

        ReviewListResponse response = service.getAccommodationReviews(7L, 0, 10);

        assertEquals(4.3, response.averageRating());
        assertEquals(3L, response.reviewCount());
        assertEquals(3, response.reviews().content().size());
        assertEquals("홍*동", response.reviews().content().get(0).reviewerName());
        assertEquals("탈퇴한 회원", response.reviews().content().get(1).reviewerName());
        assertEquals("trackC", response.reviews().content().get(2).spotifyTrackId());
    }

    @Test
    @DisplayName("리뷰가 없으면 평균 0.0, 개수 0")
    void emptyReviews() {
        when(accommodationCardQueryService.isListed(7L)).thenReturn(true);
        when(reviews.summarizeRating(7L, ReviewStatus.VISIBLE)).thenReturn(new RatingSummary(null, 0L));
        when(reviews.findByAccommodationIdAndStatus(eq(7L), eq(ReviewStatus.VISIBLE), any()))
                .thenReturn(Page.empty());
        when(reviewers.findByUserIds(List.of())).thenReturn(Map.of());

        ReviewListResponse response = service.getAccommodationReviews(7L, 0, 10);

        assertEquals(0.0, response.averageRating());
        assertEquals(0L, response.reviewCount());
        assertEquals(0, response.reviews().content().size());
    }

    @Test
    @DisplayName("페이지 크기는 1~50으로 제한하고 최신순(id 내림차순)으로 조회한다")
    void clampPageSize() {
        when(accommodationCardQueryService.isListed(7L)).thenReturn(true);
        when(reviews.summarizeRating(7L, ReviewStatus.VISIBLE)).thenReturn(new RatingSummary(null, 0L));
        when(reviews.findByAccommodationIdAndStatus(eq(7L), eq(ReviewStatus.VISIBLE), any()))
                .thenReturn(Page.empty());

        service.getAccommodationReviews(7L, -1, 500);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(reviews).findByAccommodationIdAndStatus(eq(7L), eq(ReviewStatus.VISIBLE), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(50, pageable.getValue().getPageSize());
        assertEquals(Sort.Direction.DESC, pageable.getValue().getSort().getOrderFor("id").getDirection());
    }

    @Test
    @DisplayName("공개 중이 아닌 숙소면 ACCOMMODATION_NOT_FOUND")
    void rejectUnlistedAccommodation() {
        when(accommodationCardQueryService.isListed(7L)).thenReturn(false);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.getAccommodationReviews(7L, 0, 10));

        assertEquals(ReviewErrorCode.ACCOMMODATION_NOT_FOUND, error.getErrorCode());
        verify(reviews, never()).findByAccommodationIdAndStatus(any(), any(), any());
    }

    @Test
    @DisplayName("이름 가리기: 첫 글자와 마지막 글자만 남긴다")
    void maskName() {
        assertEquals("홍*동", ReviewQueryService.maskName("홍길동"));
        assertEquals("남**수", ReviewQueryService.maskName("남궁민수"));
        assertEquals("김*", ReviewQueryService.maskName("김수"));
        assertEquals("*", ReviewQueryService.maskName("김"));
        assertEquals("회원", ReviewQueryService.maskName(" "));
        assertEquals("회원", ReviewQueryService.maskName(null));
    }
}
