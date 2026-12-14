package com.preen.preen_backend.review.controller;

import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.review.dto.ReviewCreateRequest;
import com.preen.preen_backend.review.dto.ReviewListResponse;
import com.preen.preen_backend.review.dto.ReviewResponse;
import com.preen.preen_backend.review.dto.ReviewSort;
import com.preen.preen_backend.review.service.MyReviewQueryService;
import com.preen.preen_backend.review.service.ReviewCommandService;
import com.preen.preen_backend.review.service.ReviewQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 음악 리뷰 API
 * 리뷰 작성은 로그인한 회원만, 숙소 리뷰 목록은 AccommodationSecurityRules(/api/accommodations/** GET)에 따라 누구나 볼 수 있다.
 */
@RestController
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewCommandService reviewCommandService;
    private final ReviewQueryService reviewQueryService;
    private final MyReviewQueryService myReviewQueryService;

    /** 이용을 마친 내 예약에 음악 리뷰 작성 (예약당 1개) */
    @PostMapping("/api/reservations/{reservationId:\\d+}/review")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReviewResponse> createReview(
            @AuthenticationPrincipal AuthenticatedUser authUser,
            @PathVariable("reservationId") Long reservationId,
            @Valid @RequestBody ReviewCreateRequest request) {
        return ApiResponse.ok(reviewCommandService.createReview(authUser.userId(), reservationId, request));
    }

    /** 내 예약에 남긴 리뷰. 아직 남기지 않았으면 data가 null이다. */
    @GetMapping("/api/reservations/{reservationId:\\d+}/review")
    public ApiResponse<ReviewResponse> getMyReview(
            @AuthenticationPrincipal AuthenticatedUser authUser,
            @PathVariable("reservationId") Long reservationId) {
        return ApiResponse.ok(myReviewQueryService.getMyReview(authUser.userId(), reservationId));
    }

    /**
     * 숙소 리뷰 목록 (평균 별점, 리뷰 수, 리뷰 한 페이지).
     * rating(1~5)을 주면 그 별점 리뷰만, sort는 LATEST(기본)·RATING_DESC·RATING_ASC.
     */
    @GetMapping("/api/accommodations/{accommodationId:\\d+}/reviews")
    public ApiResponse<ReviewListResponse> getAccommodationReviews(
            @PathVariable("accommodationId") Long accommodationId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            @RequestParam(name = "rating", required = false) Integer rating,
            @RequestParam(name = "sort", defaultValue = "LATEST") ReviewSort sort) {
        return ApiResponse.ok(reviewQueryService.getAccommodationReviews(accommodationId, page, size, rating, sort));
    }
}
