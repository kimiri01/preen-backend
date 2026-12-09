package com.preen.preen_backend.favorite.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.accommodation.dto.AccommodationSummaryResponse;
import com.preen.preen_backend.accommodation.service.AccommodationCardQueryService;
import com.preen.preen_backend.favorite.repository.FavoriteRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 찜 목록 조회(FavoriteQueryService) 단위 테스트 */
class FavoriteQueryServiceTest {

    private final FavoriteRepository favorites = mock(FavoriteRepository.class);
    private final AccommodationCardQueryService accommodationCardQueryService =
            mock(AccommodationCardQueryService.class);
    private final FavoriteQueryService service =
            new FavoriteQueryService(favorites, accommodationCardQueryService);

    @Test
    @DisplayName("찜한 숙소 ID를 최근에 찜한 순서 그대로 돌려준다")
    void getMyFavoriteIds() {
        when(favorites.findAccommodationIdsByUserId(1L)).thenReturn(List.of(9L, 2L));

        assertEquals(List.of(9L, 2L), service.getMyFavoriteIds(1L));
    }

    @Test
    @DisplayName("찜한 숙소 ID 순서 그대로 숙소 카드 목록을 만든다")
    void getMyFavoritesKeepsOrder() {
        List<Long> ids = List.of(9L, 2L);
        List<AccommodationSummaryResponse> cards = List.of(
                new AccommodationSummaryResponse(9L, "A", null, null, null, null, null, null, null),
                new AccommodationSummaryResponse(2L, "B", null, null, null, null, null, null, null));
        when(favorites.findAccommodationIdsByUserId(1L)).thenReturn(ids);
        when(accommodationCardQueryService.getListedSummariesInOrder(ids)).thenReturn(cards);

        assertEquals(cards, service.getMyFavorites(1L));
    }
}
