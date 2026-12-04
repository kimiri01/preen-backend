package com.preen.preen_backend.review.dto;

import com.preen.preen_backend.review.entity.Review;
import java.time.Instant;

/** 작성한 리뷰 */
public record ReviewResponse(
        Long id,
        String reservationNo,
        Long accommodationId,
        int rating,
        String spotifyTrackId,
        Instant createdAt
) {
    public static ReviewResponse of(Review review, String reservationNo) {
        return new ReviewResponse(review.getId(), reservationNo, review.getAccommodationId(),
                review.getRating(), review.getSpotifyTrackId(), review.getCreatedAt());
    }
}
