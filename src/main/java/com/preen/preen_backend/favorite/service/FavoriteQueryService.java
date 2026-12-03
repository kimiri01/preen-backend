package com.preen.preen_backend.favorite.service;

import com.preen.preen_backend.accommodation.dto.AccommodationSummaryResponse;
import com.preen.preen_backend.accommodation.service.AccommodationCardQueryService;
import com.preen.preen_backend.favorite.repository.FavoriteRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 로그인 회원의 찜 목록 조회 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FavoriteQueryService {

    private final FavoriteRepository favorites;
    private final AccommodationCardQueryService accommodationCardQueryService;

    /** 찜한 숙소 ID (최근에 찜한 순서). 숙소 카드의 하트 표시에 쓴다. */
    public List<Long> getMyFavoriteIds(long userId) {
        return favorites.findAccommodationIdsByUserId(userId);
    }

    /** 찜한 숙소 카드 목록 (최근에 찜한 순서). 비공개로 바뀐 숙소는 빠진다. */
    public List<AccommodationSummaryResponse> getMyFavorites(long userId) {
        return accommodationCardQueryService.getListedSummariesInOrder(favorites.findAccommodationIdsByUserId(userId));
    }
}
