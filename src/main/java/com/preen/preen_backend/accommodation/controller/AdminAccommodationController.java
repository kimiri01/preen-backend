package com.preen.preen_backend.accommodation.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.preen.preen_backend.accommodation.domain.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.dto.AdminAccommodationSummaryResponse;
import com.preen.preen_backend.accommodation.service.AdminAccommodationQueryService;
import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;

import lombok.RequiredArgsConstructor;

/** 관리자 숙소 관리 API. ADMIN이 아니면 Service에서 ADMIN_ONLY(403)를 던진다. */
@RestController
@RequestMapping("/api/admin/accommodations")
@RequiredArgsConstructor
public class AdminAccommodationController {

	private final AdminAccommodationQueryService adminAccommodationQueryService;

	/** GET /api/admin/accommodations : 판매 상태별(기본 PENDING) 숙소 목록 */
	@GetMapping
	public ApiResponse<PageResponse<AdminAccommodationSummaryResponse>> getAccommodations(
			@AuthenticationPrincipal AuthenticatedUser user,
			@RequestParam(name = "status", defaultValue = "PENDING") ListingStatus status,
			@RequestParam(name = "page", defaultValue = "0") int page,
			@RequestParam(name = "size", defaultValue = "20") int size) {
		return ApiResponse.ok(adminAccommodationQueryService.getAccommodations(user, status, page, size));
	}
}
