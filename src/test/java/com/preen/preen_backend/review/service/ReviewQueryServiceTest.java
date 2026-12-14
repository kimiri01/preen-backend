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
import com.preen.preen_backend.auth.service.UserProfileQueryService;
import com.preen.preen_backend.auth.service.UserProfileQueryService.UserDisplayInfo;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.exception.CommonErrorCode;
import com.preen.preen_backend.review.dto.ReviewListResponse;
import com.preen.preen_backend.review.dto.ReviewSort;
import com.preen.preen_backend.review.entity.Review;
import com.preen.preen_backend.review.entity.Review.ReviewStatus;
import com.preen.preen_backend.review.exception.ReviewErrorCode;
import com.preen.preen_backend.review.repository.RatingSummary;
import com.preen.preen_backend.review.repository.ReviewRepository;
import com.preen.preen_backend.review.repository.ReviewReservationRepository;
import java.time.LocalDate;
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
    private final UserProfileQueryService reviewers = mock(UserProfileQueryService.class);
    private final ReviewReservationRepository reviewReservations = mock(ReviewReservationRepository.class);
    private final AccommodationCardQueryService accommodationCardQueryService =
            mock(AccommodationCardQueryService.class);
    private final ReviewQueryService service =
            new ReviewQueryService(reviews, reviewers, reviewReservations, accommodationCardQueryService);

    @Test
    @DisplayName("평균 별점은 소수 첫째 자리로 반올림하고, 작성자 이름은 가리고, 탈퇴 회원은 '탈퇴한 회원'으로, 이용 완료 날짜는 예약 체크아웃으로 보여 준다")
    void getReviewsWithSummaryAndMaskedNames() {
        when(accommodationCardQueryService.isListed(7L)).thenReturn(true);
        when(reviews.summarizeRating(7L, ReviewStatus.VISIBLE)).thenReturn(new RatingSummary(4.25, 3L));
        Pageable pageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "id"));
        Page<Review> page = new PageImpl<>(List.of(
                Review.create(30L, 7L, 1L, 5, "trackA"),
                Review.create(20L, 7L, 2L, 4, "trackB"),
                Review.create(10L, 7L, 1L, 4, "trackC")), pageable, 3);
        when(reviews.findByAccommodationIdAndStatus(eq(7L), eq(ReviewStatus.VISIBLE), any())).thenReturn(page);
        when(reviewers.findDisplayInfos(List.of(1L, 2L))).thenReturn(Map.of(
                1L, new UserDisplayInfo("홍길동", false),
                2L, new UserDisplayInfo("김수", true)));
        when(reviewReservations.findCheckOutsByIds(List.of(30L, 20L, 10L))).thenReturn(Map.of(
                30L, LocalDate.of(2026, 10, 18),
                20L, LocalDate.of(2026, 10, 15),
                10L, LocalDate.of(2026, 9, 2)));

        ReviewListResponse response = service.getAccommodationReviews(7L, 0, 10, null, null);

        assertEquals(4.3, response.averageRating());
        assertEquals(3L, response.reviewCount());
        assertEquals(3, response.reviews().content().size());
        assertEquals("홍*동", response.reviews().content().get(0).reviewerName());
        assertEquals("탈퇴한 회원", response.reviews().content().get(1).reviewerName());
        assertEquals("trackC", response.reviews().content().get(2).spotifyTrackId());
        assertEquals(LocalDate.of(2026, 10, 18), response.reviews().content().get(0).checkOut());
    }

    @Test
    @DisplayName("별점을 주면 그 별점 리뷰만 찾고, 별점 높은 순은 별점이 같으면 최신 리뷰가 먼저 온다")
    void filterByRatingAndSortByRating() {
        when(accommodationCardQueryService.isListed(7L)).thenReturn(true);
        when(reviews.summarizeRating(7L, ReviewStatus.VISIBLE)).thenReturn(new RatingSummary(4.0, 4L));
        when(reviews.findByAccommodationIdAndStatusAndRating(eq(7L), eq(ReviewStatus.VISIBLE), eq(5), any()))
                .thenReturn(Page.empty());

        ReviewListResponse response = service.getAccommodationReviews(7L, 0, 10, 5, ReviewSort.RATING_DESC);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(reviews).findByAccommodationIdAndStatusAndRating(
                eq(7L), eq(ReviewStatus.VISIBLE), eq(5), pageable.capture());
        verify(reviews, never()).findByAccommodationIdAndStatus(any(), any(), any());
        List<Sort.Order> orders = pageable.getValue().getSort().toList();
        assertEquals(List.of(Sort.Order.desc("rating"), Sort.Order.desc("id")), orders);
        // 리뷰 수는 필터와 관계없이 숙소 전체 기준
        assertEquals(4L, response.reviewCount());
    }

    @Test
    @DisplayName("별점 낮은 순은 별점 오름차순, 같으면 최신 리뷰가 먼저 온다")
    void sortByRatingAscending() {
        when(accommodationCardQueryService.isListed(7L)).thenReturn(true);
        when(reviews.findByAccommodationIdAndStatus(eq(7L), eq(ReviewStatus.VISIBLE), any()))
                .thenReturn(Page.empty());

        service.getAccommodationReviews(7L, 0, 10, null, ReviewSort.RATING_ASC);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(reviews).findByAccommodationIdAndStatus(eq(7L), eq(ReviewStatus.VISIBLE), pageable.capture());
        assertEquals(List.of(Sort.Order.asc("rating"), Sort.Order.desc("id")),
                pageable.getValue().getSort().toList());
    }

    @Test
    @DisplayName("별점 필터가 1~5가 아니면 INVALID_INPUT")
    void rejectInvalidRatingFilter() {
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.getAccommodationReviews(7L, 0, 10, 6, null));

        assertEquals(CommonErrorCode.INVALID_INPUT, error.getErrorCode());
        verify(reviews, never()).findByAccommodationIdAndStatusAndRating(any(), any(), any(Integer.class), any());
    }

    @Test
    @DisplayName("리뷰가 없으면 평균 0.0, 개수 0")
    void emptyReviews() {
        when(accommodationCardQueryService.isListed(7L)).thenReturn(true);
        when(reviews.summarizeRating(7L, ReviewStatus.VISIBLE)).thenReturn(new RatingSummary(null, 0L));
        when(reviews.findByAccommodationIdAndStatus(eq(7L), eq(ReviewStatus.VISIBLE), any()))
                .thenReturn(Page.empty());
        when(reviewers.findDisplayInfos(List.of())).thenReturn(Map.of());

        ReviewListResponse response = service.getAccommodationReviews(7L, 0, 10, null, null);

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

        service.getAccommodationReviews(7L, -1, 500, null, null);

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
                () -> service.getAccommodationReviews(7L, 0, 10, null, null));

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
