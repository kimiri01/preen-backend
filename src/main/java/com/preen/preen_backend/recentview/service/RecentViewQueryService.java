package com.preen.preen_backend.recentview.service;

import com.preen.preen_backend.accommodation.dto.AccommodationSummaryResponse;
import com.preen.preen_backend.accommodation.service.AccommodationCardQueryService;
import com.preen.preen_backend.recentview.repository.RecentlyViewedAccommodationRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 로그인 회원의 최근 본 숙소 목록을 조회한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecentViewQueryService {

    private final RecentlyViewedAccommodationRepository recentViews;
    private final AccommodationCardQueryService accommodationCardQueryService;

    /**
     * 최근에 본 순서대로 숙소 카드 정보를 돌려준다.
     * 카드 정보는 기존 "최근 본 숙소" 조회(GET /api/accommodations/recent)와 같은 방식으로 만들어서
     * 비공개로 바뀐 숙소는 빠진다.
     */
    public List<AccommodationSummaryResponse> getMine(long userId) {
        List<Long> ids = recentViews.findAccommodationIdsByUserId(userId,
                PageRequest.of(0, RecentViewCommandService.MAX_ITEMS));
        return accommodationCardQueryService.getRecentlyViewed(ids);
    }
}
