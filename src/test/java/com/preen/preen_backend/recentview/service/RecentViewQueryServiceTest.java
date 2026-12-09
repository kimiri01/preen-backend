package com.preen.preen_backend.recentview.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.accommodation.dto.AccommodationSummaryResponse;
import com.preen.preen_backend.accommodation.service.AccommodationCardQueryService;
import com.preen.preen_backend.recentview.repository.RecentlyViewedAccommodationRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/** 회원별 최근 본 숙소 조회(RecentViewQueryService) 단위 테스트 */
class RecentViewQueryServiceTest {

    private final RecentlyViewedAccommodationRepository recentViews =
            mock(RecentlyViewedAccommodationRepository.class);
    private final AccommodationCardQueryService accommodationCardQueryService =
            mock(AccommodationCardQueryService.class);
    private final RecentViewQueryService service =
            new RecentViewQueryService(recentViews, accommodationCardQueryService);

    @Test
    @DisplayName("최근 10개의 숙소 ID를 본 순서 그대로 숙소 카드 조회에 넘긴다")
    void getMineKeepsViewedOrder() {
        List<Long> ids = List.of(7L, 3L, 12L);
        List<AccommodationSummaryResponse> cards = List.of();
        when(recentViews.findAccommodationIdsByUserId(eq(1L), any(Pageable.class))).thenReturn(ids);
        when(accommodationCardQueryService.getRecentlyViewed(ids)).thenReturn(cards);

        assertEquals(cards, service.getMine(1L));
        verify(recentViews).findAccommodationIdsByUserId(eq(1L),
                eq(PageRequest.of(0, RecentViewCommandService.MAX_ITEMS)));
    }
}
