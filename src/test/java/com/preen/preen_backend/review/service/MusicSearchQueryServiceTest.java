package com.preen.preen_backend.review.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.exception.CommonErrorCode;
import com.preen.preen_backend.common.util.RateLimiter;
import com.preen.preen_backend.review.client.SpotifyClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** 음악 검색(MusicSearchQueryService) 단위 테스트 */
class MusicSearchQueryServiceTest {

    private final SpotifyClient spotifyClient = mock(SpotifyClient.class);
    private final RateLimiter rateLimiter = mock(RateLimiter.class);
    private final MusicSearchQueryService service = new MusicSearchQueryService(spotifyClient, rateLimiter);

    @Test
    @DisplayName("검색어 앞뒤 공백을 빼고, limit이 없으면 10개로 검색한다")
    void searchWithDefaultLimit() {
        service.searchTracks(1L, "  아이유 밤편지 ", null);

        verify(rateLimiter).check("music-search:1", MusicSearchQueryService.SEARCH_PER_MINUTE);
        verify(spotifyClient).searchTracks("아이유 밤편지", 10);
    }

    @Test
    @DisplayName("limit은 1~20으로 제한한다")
    void clampLimit() {
        service.searchTracks(1L, "song", 100);
        service.searchTracks(1L, "song", 0);

        verify(spotifyClient).searchTracks("song", 20);
        verify(spotifyClient).searchTracks("song", 1);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("검색어가 비어 있으면 INVALID_INPUT")
    void rejectBlankQuery(String query) {
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.searchTracks(1L, query, null));

        assertEquals(CommonErrorCode.INVALID_INPUT, error.getErrorCode());
        verify(spotifyClient, never()).searchTracks(anyString(), anyInt());
    }

    @Test
    @DisplayName("검색어가 100자를 넘으면 INVALID_INPUT")
    void rejectTooLongQuery() {
        String query = "가".repeat(MusicSearchQueryService.MAX_QUERY_LENGTH + 1);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.searchTracks(1L, query, null));

        assertEquals(CommonErrorCode.INVALID_INPUT, error.getErrorCode());
    }
}
