package com.preen.preen_backend.review.dto;

import com.preen.preen_backend.review.entity.Review;
import com.preen.preen_backend.review.entity.Review.ReviewStatus;

/** 관리자 리뷰 숨김 결과 */
public record ReviewHideResponse(Long reviewId, ReviewStatus status) {

    public static ReviewHideResponse of(Review review) {
        return new ReviewHideResponse(review.getId(), review.getStatus());
    }
}
