package com.preen.preen_backend.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 음악 리뷰 작성 요청 (별점 1~5 + Spotify 트랙 ID) */
public record ReviewCreateRequest(
        @NotNull(message = "별점을 선택해 주세요.")
        @Min(value = 1, message = "별점은 1~5점입니다.")
        @Max(value = 5, message = "별점은 1~5점입니다.")
        Integer rating,

        @NotBlank(message = "곡을 선택해 주세요.")
        @Size(max = 64, message = "곡 정보가 올바르지 않습니다.")
        String spotifyTrackId
) {
}
