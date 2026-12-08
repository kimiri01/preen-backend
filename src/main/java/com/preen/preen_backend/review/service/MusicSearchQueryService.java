package com.preen.preen_backend.review.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.exception.CommonErrorCode;
import com.preen.preen_backend.common.util.RateLimiter;
import com.preen.preen_backend.review.client.SpotifyClient;
import com.preen.preen_backend.review.dto.MusicTrackResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 리뷰에 붙일 곡 검색 (Spotify 키는 프론트에 둘 수 없어 서버가 대신 호출한다) */
@Service
@RequiredArgsConstructor
public class MusicSearchQueryService {

    static final int DEFAULT_LIMIT = 10;
    static final int MAX_LIMIT = 20;
    static final int MAX_QUERY_LENGTH = 100;
    // 회원 1명이 1분에 검색할 수 있는 횟수 (입력할 때마다 검색하는 화면을 고려)
    static final int SEARCH_PER_MINUTE = 60;

    private final SpotifyClient spotifyClient;
    private final RateLimiter rateLimiter;

    /** 곡·가수 이름으로 검색한다. limit이 없으면 10개, 최대 20개. */
    public List<MusicTrackResponse> searchTracks(long userId, String query, Integer limit) {
        boolean isInvalidQuery = query == null || query.isBlank() || query.strip().length() > MAX_QUERY_LENGTH;
        if (isInvalidQuery) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        rateLimiter.check("music-search:" + userId, SEARCH_PER_MINUTE);

        int size = limit == null ? DEFAULT_LIMIT : Math.min(Math.max(limit, 1), MAX_LIMIT);
        return spotifyClient.searchTracks(query.strip(), size);
    }
}
