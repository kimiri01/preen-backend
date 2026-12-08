package com.preen.preen_backend.accommodation.controller;

import com.preen.preen_backend.accommodation.entity.Accommodation;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import com.preen.preen_backend.accommodation.dto.AccommodationStatusHistoryResponse;
import com.preen.preen_backend.accommodation.dto.AdminAccommodationDetailResponse;
import com.preen.preen_backend.accommodation.dto.AdminAccommodationSummaryResponse;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.ListingStatusResponse;
import com.preen.preen_backend.accommodation.dto.ListingStatusReasonRequest;
import com.preen.preen_backend.accommodation.service.AdminAccommodationQueryService;
import com.preen.preen_backend.accommodation.service.AdminAccommodationCommandService;
import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 관리자 숙소 관리 API. /api/admin/** 는 SecurityConfig에서 ADMIN만 허용한다. */
@RestController
@RequestMapping("/api/admin/accommodations")
@RequiredArgsConstructor
public class AdminAccommodationController {

	private final AdminAccommodationQueryService adminAccommodationQueryService;
	private final AdminAccommodationCommandService adminAccommodationCommandService;

	/** GET /api/admin/accommodations : 판매 상태별(기본 PENDING) 숙소 목록 */
	@GetMapping
	public ApiResponse<PageResponse<AdminAccommodationSummaryResponse>> getAccommodations(
			@AuthenticationPrincipal AuthenticatedUser user,
			@RequestParam(name = "status", defaultValue = "PENDING") Accommodation.ListingStatus status,
			@RequestParam(name = "page", defaultValue = "0") int page,
			@RequestParam(name = "size", defaultValue = "20") int size) {
		return ApiResponse.ok(adminAccommodationQueryService.getAccommodations(user, status, page, size));
	}

	/** GET /api/admin/accommodations/{id} : 검수용 숙소 상세 (사업자 정보 포함) */
	@GetMapping("/{id:\\d+}")
	public ApiResponse<AdminAccommodationDetailResponse> getDetail(
			@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable("id") Long id) {
		return ApiResponse.ok(adminAccommodationQueryService.getDetail(user, id));
	}

	/** GET /api/admin/accommodations/{id}/status-history : 판매 상태 변경 이력 (최근 것부터) */
	@GetMapping("/{id:\\d+}/status-history")
	public ApiResponse<List<AccommodationStatusHistoryResponse>> getStatusHistory(
			@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable("id") Long id) {
		return ApiResponse.ok(adminAccommodationQueryService.getStatusHistory(user, id));
	}

	/** POST /api/admin/accommodations/{id}/approve : 승인 */
	@PostMapping("/{id}/approve")
	public ApiResponse<ListingStatusResponse> approve(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable Long id) {
		return ApiResponse.ok(adminAccommodationCommandService.approve(user.userId(), id));
	}

	/** POST /api/admin/accommodations/{id}/reject : 반려. 본문의 사유를 호스트에게 보여 준다. */
	@PostMapping("/{id}/reject")
	public ApiResponse<ListingStatusResponse> reject(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable Long id, @Valid @RequestBody ListingStatusReasonRequest request) {
		return ApiResponse.ok(adminAccommodationCommandService.reject(user.userId(), id, request.reason()));
	}

	/** POST /api/admin/accommodations/{id}/suspend : 정지. 본문의 사유를 호스트에게 보여 준다. */
	@PostMapping("/{id}/suspend")
	public ApiResponse<ListingStatusResponse> suspend(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable Long id, @Valid @RequestBody ListingStatusReasonRequest request) {
		return ApiResponse.ok(adminAccommodationCommandService.suspend(user.userId(), id, request.reason()));
	}

	/** POST /api/admin/accommodations/{id}/unsuspend : 정지 해제 */
	@PostMapping("/{id}/unsuspend")
	public ApiResponse<ListingStatusResponse> unsuspend(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable Long id) {
		return ApiResponse.ok(adminAccommodationCommandService.unsuspend(user.userId(), id));
	}
}
