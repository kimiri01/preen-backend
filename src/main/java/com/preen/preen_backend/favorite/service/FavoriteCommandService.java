package com.preen.preen_backend.favorite.service;

import com.preen.preen_backend.accommodation.service.AccommodationCardQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.favorite.entity.Favorite;
import com.preen.preen_backend.favorite.exception.FavoriteErrorCode;
import com.preen.preen_backend.favorite.repository.FavoriteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 로그인 회원의 찜 추가·해제 */
@Service
@RequiredArgsConstructor
public class FavoriteCommandService {

    private final FavoriteRepository favorites;
    private final AccommodationCardQueryService accommodationCardQueryService;

    /**
     * 공개 중인 숙소를 찜한다. 이미 찜한 숙소면 그대로 둔다 (여러 번 눌러도 결과가 같다).
     * 같은 숙소를 동시에 두 번 찜하면 DB 유니크 키가 한 줄만 남기므로, 그 오류는 "이미 찜함"으로 본다.
     * 그래서 이 메서드에는 @Transactional을 붙이지 않는다 (저장 실패가 바깥 트랜잭션을 망치지 않게).
     */
    public void addFavorite(long userId, long accommodationId) {
        boolean isListed = accommodationCardQueryService.isListed(accommodationId);
        if (!isListed) {
            throw new BusinessException(FavoriteErrorCode.ACCOMMODATION_NOT_FOUND);
        }
        boolean alreadyFavorite = favorites.existsByUserIdAndAccommodationId(userId, accommodationId);
        if (alreadyFavorite) {
            return;
        }
        try {
            favorites.saveAndFlush(Favorite.of(userId, accommodationId));
        } catch (DataIntegrityViolationException alreadySavedAtTheSameTime) {
            // 동시에 들어온 다른 요청이 먼저 저장했다. 결과(찜한 상태)는 같으므로 성공으로 본다.
        }
    }

    /** 찜 해제. 찜하지 않았던 숙소여도 오류 없이 끝난다. */
    @Transactional
    public void removeFavorite(long userId, long accommodationId) {
        favorites.deleteByUserIdAndAccommodationId(userId, accommodationId);
    }
}
