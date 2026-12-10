package com.preen.preen_backend.review.dto;

/** 음악 검색 결과 곡 1개 (albumImageUrl은 없으면 null) */
public record MusicTrackResponse(
        String trackId,
        String title,
        String artist,
        String albumImageUrl
) {
}
