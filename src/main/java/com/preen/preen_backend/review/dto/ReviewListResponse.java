package com.preen.preen_backend.review.dto;

import com.preen.preen_backend.common.response.PageResponse;

/** 숙소 리뷰 목록 (평균 별점은 소수 첫째 자리까지, 리뷰가 없으면 0.0) */
public record ReviewListResponse(
        double averageRating,
        long reviewCount,
        PageResponse<ReviewItemResponse> reviews
) {
}
