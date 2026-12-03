package com.preen.preen_backend.favorite.controller;

import com.preen.preen_backend.accommodation.dto.AccommodationSummaryResponse;
import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.favorite.service.FavoriteCommandService;
import com.preen.preen_backend.favorite.service.FavoriteQueryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인 회원의 찜 API
 * SecurityRuleContributor에 공개 경로로 등록하지 않았으므로 로그인한 회원만 호출할 수 있다.
 */
@RestController
@RequiredArgsConstructor
public class FavoriteController {

    private final FavoriteQueryService favoriteQueryService;
    private final FavoriteCommandService favoriteCommandService;

    /** 내가 찜한 숙소 목록 (마이페이지 "찜한 숙소", 최근에 찜한 순서) */
    @GetMapping("/api/me/favorites")
    public ResponseEntity<ApiResponse<List<AccommodationSummaryResponse>>> getMyFavorites(
            @AuthenticationPrincipal AuthenticatedUser authUser) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(favoriteQueryService.getMyFavorites(authUser.userId())));
    }

    /** 내가 찜한 숙소 ID 목록 (숙소 카드의 하트 표시용) */
    @GetMapping("/api/me/favorites/ids")
    public ResponseEntity<ApiResponse<List<Long>>> getMyFavoriteIds(
            @AuthenticationPrincipal AuthenticatedUser authUser) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(favoriteQueryService.getMyFavoriteIds(authUser.userId())));
    }

    /** 찜하기. 이미 찜한 숙소여도 성공(204)이다. */
    @PutMapping("/api/me/favorites/{accommodationId:\\d+}")
    public ResponseEntity<Void> addFavorite(
            @AuthenticationPrincipal AuthenticatedUser authUser,
            @PathVariable("accommodationId") Long accommodationId) {
        favoriteCommandService.addFavorite(authUser.userId(), accommodationId);
        return ResponseEntity.noContent().build();
    }

    /** 찜 해제. 찜하지 않은 숙소여도 성공(204)이다. */
    @DeleteMapping("/api/me/favorites/{accommodationId:\\d+}")
    public ResponseEntity<Void> removeFavorite(
            @AuthenticationPrincipal AuthenticatedUser authUser,
            @PathVariable("accommodationId") Long accommodationId) {
        favoriteCommandService.removeFavorite(authUser.userId(), accommodationId);
        return ResponseEntity.noContent().build();
    }
}
