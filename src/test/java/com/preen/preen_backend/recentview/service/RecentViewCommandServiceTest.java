package com.preen.preen_backend.recentview.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.accommodation.service.AccommodationCardQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.recentview.exception.RecentViewErrorCode;
import com.preen.preen_backend.recentview.repository.RecentlyViewedAccommodationRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 회원별 최근 본 숙소 기록(RecentViewCommandService) 단위 테스트 */
class RecentViewCommandServiceTest {

    private final RecentlyViewedAccommodationRepository recentViews =
            mock(RecentlyViewedAccommodationRepository.class);
    private final AccommodationCardQueryService accommodationCardQueryService =
            mock(AccommodationCardQueryService.class);
    // 서버 시계는 UTC 2026-12-02 01:00 → 한국 시각 10:00
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-02T01:00:00Z"), ZoneOffset.UTC);

    private RecentViewCommandService service;

    @BeforeEach
    void setUp() {
        service = new RecentViewCommandService(recentViews, accommodationCardQueryService, clock);
    }

    @Test
    @DisplayName("공개 숙소는 한국 시각으로 기록하고 최근 10개만 남긴다")
    void recordListedAccommodation() {
        when(accommodationCardQueryService.isListed(5L)).thenReturn(true);

        service.record(1L, 5L);

        verify(recentViews).upsert(1L, 5L, LocalDateTime.of(2026, 12, 2, 10, 0));
        verify(recentViews).deleteOlderThanRecent(1L, RecentViewCommandService.MAX_ITEMS);
    }

    @Test
    @DisplayName("없거나 비공개인 숙소는 기록하지 않고 ACCOMMODATION_NOT_FOUND 오류를 낸다")
    void rejectUnlistedAccommodation() {
        when(accommodationCardQueryService.isListed(999L)).thenReturn(false);

        BusinessException exception = assertThrows(BusinessException.class, () -> service.record(1L, 999L));

        assertEquals(RecentViewErrorCode.ACCOMMODATION_NOT_FOUND, exception.getErrorCode());
        verify(recentViews, never()).upsert(anyLong(), anyLong(), any());
        verify(recentViews, never()).deleteOlderThanRecent(anyLong(), anyInt());
    }
}
