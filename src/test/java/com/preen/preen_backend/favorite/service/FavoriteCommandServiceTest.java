package com.preen.preen_backend.favorite.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.accommodation.service.AccommodationCardQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.favorite.entity.Favorite;
import com.preen.preen_backend.favorite.exception.FavoriteErrorCode;
import com.preen.preen_backend.favorite.repository.FavoriteRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

/** 찜 추가·해제(FavoriteCommandService) 단위 테스트 */
class FavoriteCommandServiceTest {

    private final FavoriteRepository favorites = mock(FavoriteRepository.class);
    private final AccommodationCardQueryService accommodationCardQueryService =
            mock(AccommodationCardQueryService.class);
    private final FavoriteCommandService service =
            new FavoriteCommandService(favorites, accommodationCardQueryService);

    @Test
    @DisplayName("공개 숙소를 처음 찜하면 회원 ID와 숙소 ID로 저장한다")
    void addNewFavorite() {
        when(accommodationCardQueryService.isListed(5L)).thenReturn(true);
        when(favorites.existsByUserIdAndAccommodationId(1L, 5L)).thenReturn(false);

        service.addFavorite(1L, 5L);

        ArgumentCaptor<Favorite> saved = ArgumentCaptor.forClass(Favorite.class);
        verify(favorites).saveAndFlush(saved.capture());
        assertEquals(1L, saved.getValue().getUserId());
        assertEquals(5L, saved.getValue().getAccommodationId());
    }

    @Test
    @DisplayName("이미 찜한 숙소는 다시 저장하지 않는다")
    void skipAlreadyFavorite() {
        when(accommodationCardQueryService.isListed(5L)).thenReturn(true);
        when(favorites.existsByUserIdAndAccommodationId(1L, 5L)).thenReturn(true);

        service.addFavorite(1L, 5L);

        verify(favorites, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("동시에 들어온 요청이 먼저 저장해서 유니크 키 오류가 나도 성공으로 본다")
    void treatDuplicateKeyAsSuccess() {
        when(accommodationCardQueryService.isListed(5L)).thenReturn(true);
        when(favorites.existsByUserIdAndAccommodationId(1L, 5L)).thenReturn(false);
        when(favorites.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertDoesNotThrow(() -> service.addFavorite(1L, 5L));
    }

    @Test
    @DisplayName("없거나 비공개인 숙소는 찜할 수 없고 ACCOMMODATION_NOT_FOUND 오류를 낸다")
    void rejectUnlistedAccommodation() {
        when(accommodationCardQueryService.isListed(999L)).thenReturn(false);

        BusinessException exception = assertThrows(BusinessException.class, () -> service.addFavorite(1L, 999L));

        assertEquals(FavoriteErrorCode.ACCOMMODATION_NOT_FOUND, exception.getErrorCode());
        verify(favorites, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("찜 해제는 본인 회원 ID 기준으로 지운다")
    void removeFavorite() {
        service.removeFavorite(1L, 5L);

        verify(favorites).deleteByUserIdAndAccommodationId(1L, 5L);
    }
}
