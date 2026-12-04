package com.preen.preen_backend.review.repository;

/** 숙소의 평균 별점과 리뷰 수. 리뷰가 없으면 averageRating은 null이다. */
public record RatingSummary(Double averageRating, Long reviewCount) {
}
