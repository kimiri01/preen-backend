package com.preen.preen_backend.review.controller;

import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.review.dto.MusicTrackResponse;
import com.preen.preen_backend.review.service.MusicSearchQueryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 리뷰에 붙일 곡 검색 API (로그인한 회원만) */
@RestController
@RequiredArgsConstructor
public class MusicSearchController {

    private final MusicSearchQueryService musicSearchQueryService;

    /** 곡·가수 이름으로 Spotify 곡 검색 */
    @GetMapping("/api/music/search")
    public ApiResponse<List<MusicTrackResponse>> searchTracks(
            @AuthenticationPrincipal AuthenticatedUser authUser,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "limit", required = false) Integer limit) {
        return ApiResponse.ok(musicSearchQueryService.searchTracks(authUser.userId(), query, limit));
    }
}
