package com.preen.preen_backend.review.dto;

/** 숙소 리뷰 목록 정렬. 별점이 같으면 최신 리뷰가 먼저 온다. */
public enum ReviewSort {
    /** 최신순 */
    LATEST,
    /** 별점 높은 순 */
    RATING_DESC,
    /** 별점 낮은 순 */
    RATING_ASC
}
