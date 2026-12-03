package com.preen.preen_backend.review.dto;

import com.preen.preen_backend.review.entity.Review;
import java.time.Instant;

/** 숙소 리뷰 목록의 리뷰 1건 (작성자 이름은 일부를 가린다) */
public record ReviewItemResponse(
        Long id,
        int rating,
        String spotifyTrackId,
        String reviewerName,
        Instant createdAt
) {
    public static ReviewItemResponse of(Review review, String reviewerName) {
        return new ReviewItemResponse(review.getId(), review.getRating(), review.getSpotifyTrackId(),
                reviewerName, review.getCreatedAt());
    }
}
