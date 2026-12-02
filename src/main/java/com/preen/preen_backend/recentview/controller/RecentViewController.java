package com.preen.preen_backend.recentview.controller;

import com.preen.preen_backend.accommodation.dto.AccommodationSummaryResponse;
import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.recentview.dto.RecentViewRecordRequest;
import com.preen.preen_backend.recentview.service.RecentViewCommandService;
import com.preen.preen_backend.recentview.service.RecentViewQueryService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인 회원별 최근 본 숙소 API
 * SecurityRuleContributor에 공개 경로로 등록하지 않았으므로 로그인한 회원만 호출할 수 있다.
 * (비로그인 사용자는 프론트가 브라우저에 기록하고 GET /api/accommodations/recent로 조회한다)
 */
@RestController
@RequiredArgsConstructor
public class RecentViewController {

    private final RecentViewQueryService recentViewQueryService;
    private final RecentViewCommandService recentViewCommandService;

    /** 내 최근 본 숙소 목록 (최근에 본 순서, 최대 10개) */
    @GetMapping("/api/me/recently-viewed")
    public ResponseEntity<ApiResponse<List<AccommodationSummaryResponse>>> getMine(
            @AuthenticationPrincipal AuthenticatedUser authUser) {
        // 회원마다 내용이 달라서 브라우저·프록시에 저장되지 않게 한다.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(recentViewQueryService.getMine(authUser.userId())));
    }

    /** 방금 본 숙소를 내 최근 본 숙소에 기록 */
    @PostMapping("/api/me/recently-viewed")
    public ResponseEntity<Void> record(
            @AuthenticationPrincipal AuthenticatedUser authUser,
            @Valid @RequestBody RecentViewRecordRequest request) {
        recentViewCommandService.record(authUser.userId(), request.accommodationId());
        return ResponseEntity.noContent().build();
    }
}
