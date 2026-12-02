package com.preen.preen_backend.recentview.service;

import com.preen.preen_backend.accommodation.service.AccommodationCardQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.recentview.exception.RecentViewErrorCode;
import com.preen.preen_backend.recentview.repository.RecentlyViewedAccommodationRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 로그인 회원의 최근 본 숙소를 기록한다. */
@Service
@RequiredArgsConstructor
public class RecentViewCommandService {

    /** 회원마다 남겨 두는 최근 본 숙소 수 (프론트 브라우저 기록과 같은 10개) */
    static final int MAX_ITEMS = 10;
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final RecentlyViewedAccommodationRepository recentViews;
    private final AccommodationCardQueryService accommodationCardQueryService;
    private final Clock clock;

    /** 공개 중인 숙소만 기록하고, 최근 10개를 넘는 오래된 기록은 지운다. */
    @Transactional
    public void record(long userId, long accommodationId) {
        boolean isListed = accommodationCardQueryService.isListed(accommodationId);
        if (!isListed) {
            throw new BusinessException(RecentViewErrorCode.ACCOMMODATION_NOT_FOUND);
        }
        recentViews.upsert(userId, accommodationId, LocalDateTime.now(clock.withZone(KOREA)));
        recentViews.deleteOlderThanRecent(userId, MAX_ITEMS);
    }
}
