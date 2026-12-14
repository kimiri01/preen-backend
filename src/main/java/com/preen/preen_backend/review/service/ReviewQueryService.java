package com.preen.preen_backend.review.service;

import com.preen.preen_backend.accommodation.service.AccommodationCardQueryService;
import com.preen.preen_backend.auth.service.UserProfileQueryService;
import com.preen.preen_backend.auth.service.UserProfileQueryService.UserDisplayInfo;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.exception.CommonErrorCode;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.review.dto.ReviewItemResponse;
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
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 숙소 리뷰 목록 조회 (로그인 없이 볼 수 있다) */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReviewQueryService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MIN_RATING = 1;
    private static final int MAX_RATING = 5;
    private static final String WITHDRAWN_NAME = "탈퇴한 회원";
    private static final String UNKNOWN_NAME = "회원";

    private final ReviewRepository reviews;
    private final UserProfileQueryService userProfileQueryService;
    private final ReviewReservationRepository reviewReservations;
    private final AccommodationCardQueryService accommodationCardQueryService;

    /**
     * 공개 중인 숙소의 평균 별점, 리뷰 수, 보이는 리뷰 한 페이지.
     * 평균 별점과 리뷰 수는 숙소 전체 기준이고, rating(1~5)을 주면 페이지에는 그 별점 리뷰만 담는다.
     */
    public ReviewListResponse getAccommodationReviews(long accommodationId, int page, int size,
            Integer rating, ReviewSort sort) {
        boolean isValidRating = rating == null || (rating >= MIN_RATING && rating <= MAX_RATING);
        if (!isValidRating) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        boolean isListed = accommodationCardQueryService.isListed(accommodationId);
        if (!isListed) {
            throw new BusinessException(ReviewErrorCode.ACCOMMODATION_NOT_FOUND);
        }

        RatingSummary summary = reviews.summarizeRating(accommodationId, ReviewStatus.VISIBLE);
        Pageable pageable = pageRequest(page, size, sort);
        Page<Review> found = rating == null
                ? reviews.findByAccommodationIdAndStatus(accommodationId, ReviewStatus.VISIBLE, pageable)
                : reviews.findByAccommodationIdAndStatusAndRating(
                        accommodationId, ReviewStatus.VISIBLE, rating, pageable);

        List<Long> userIds = found.getContent().stream().map(Review::getUserId).distinct().toList();
        Map<Long, UserDisplayInfo> reviewerById = userProfileQueryService.findDisplayInfos(userIds);
        List<Long> reservationIds = found.getContent().stream().map(Review::getReservationId).toList();
        Map<Long, LocalDate> checkOutByReservationId = reviewReservations.findCheckOutsByIds(reservationIds);

        PageResponse<ReviewItemResponse> reviewPage = PageResponse.of(found,
                review -> ReviewItemResponse.of(review,
                        displayName(reviewerById.get(review.getUserId())),
                        checkOutByReservationId.get(review.getReservationId())));
        return new ReviewListResponse(roundRating(summary), reviewCount(summary), reviewPage);
    }

    /** 정렬이 없으면 최신순. 별점순일 때 별점이 같으면 최신 리뷰가 먼저 온다. */
    private static Pageable pageRequest(int page, int size, ReviewSort sort) {
        Sort latest = Sort.by(Sort.Direction.DESC, "id");
        Sort order = switch (sort == null ? ReviewSort.LATEST : sort) {
            case LATEST -> latest;
            case RATING_DESC -> Sort.by(Sort.Direction.DESC, "rating").and(latest);
            case RATING_ASC -> Sort.by(Sort.Direction.ASC, "rating").and(latest);
        };
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE), order);
    }

    private static double roundRating(RatingSummary summary) {
        if (summary == null || summary.averageRating() == null) {
            return 0.0;
        }
        return Math.round(summary.averageRating() * 10) / 10.0;
    }

    private static long reviewCount(RatingSummary summary) {
        if (summary == null || summary.reviewCount() == null) {
            return 0L;
        }
        return summary.reviewCount();
    }

    private static String displayName(UserDisplayInfo reviewer) {
        if (reviewer == null || reviewer.withdrawn()) {
            return WITHDRAWN_NAME;
        }
        return maskName(reviewer.name());
    }

    /** 이름 가운데를 가린다. 예: 홍길동 → 홍*동, 남궁민수 → 남**수, 김수 → 김* */
    static String maskName(String name) {
        if (name == null || name.isBlank()) {
            return UNKNOWN_NAME;
        }
        int[] letters = name.strip().codePoints().toArray();
        if (letters.length == 1) {
            return "*";
        }
        StringBuilder masked = new StringBuilder().appendCodePoint(letters[0]);
        if (letters.length == 2) {
            return masked.append('*').toString();
        }
        masked.append("*".repeat(letters.length - 2));
        return masked.appendCodePoint(letters[letters.length - 1]).toString();
    }
}
