package com.preen.preen_backend.review.dto;

import com.preen.preen_backend.review.entity.Review;
import java.time.Instant;
import java.time.LocalDate;

/** 숙소 리뷰 목록의 리뷰 1건 (작성자 이름은 일부를 가린다). checkOut은 이용을 마친 날(예약의 체크아웃 날짜)이다. */
public record ReviewItemResponse(
        Long id,
        int rating,
        String spotifyTrackId,
        String reviewerName,
        LocalDate checkOut,
        Instant createdAt
) {
    public static ReviewItemResponse of(Review review, String reviewerName, LocalDate checkOut) {
        return new ReviewItemResponse(review.getId(), review.getRating(), review.getSpotifyTrackId(),
                reviewerName, checkOut, review.getCreatedAt());
    }
}
