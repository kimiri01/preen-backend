package com.preen.preen_backend.review.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.review.dto.ReviewHideResponse;
import com.preen.preen_backend.review.service.AdminReviewCommandService;

import lombok.RequiredArgsConstructor;

/** 관리자 리뷰 관리 API. /api/admin/** 는 SecurityConfig에서 ADMIN만 허용한다. */
@RestController
@RequestMapping("/api/admin/reviews")
@RequiredArgsConstructor
public class AdminReviewController {

    private final AdminReviewCommandService adminReviewCommandService;

    /** POST /api/admin/reviews/{reviewId}/hide : 리뷰 숨김 */
    @PostMapping("/{reviewId:\\d+}/hide")
    public ApiResponse<ReviewHideResponse> hide(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("reviewId") Long reviewId) {
        return ApiResponse.ok(adminReviewCommandService.hide(user, reviewId));
    }
}
