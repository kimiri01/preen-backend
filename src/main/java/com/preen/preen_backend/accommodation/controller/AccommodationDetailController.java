package com.preen.preen_backend.accommodation.controller;

import com.preen.preen_backend.accommodation.dto.RoomAvailabilityDtos;
import com.preen.preen_backend.accommodation.service.RoomAvailabilityQueryService;
import com.preen.preen_backend.inventory.dto.InventoryDtos;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import com.preen.preen_backend.accommodation.dto.AccommodationDetailResponse;
import com.preen.preen_backend.accommodation.service.AccommodationDetailQueryService;
import com.preen.preen_backend.common.response.ApiResponse;

import lombok.RequiredArgsConstructor;

import java.time.LocalDate;

/**
 * [kny] 숙소 상세페이지 API.
 * {accommodationId}는 숫자만 받도록 제한해서 /by-category, /recent 같은 글자 경로와 겹치지 않습니다.
 */
@RestController
@RequestMapping("/api/accommodations")
@RequiredArgsConstructor
public class AccommodationDetailController {

	private final AccommodationDetailQueryService accommodationDetailQueryService;
	private final RoomAvailabilityQueryService roomAvailabilityQueryService;

	/** GET /api/accommodations/{accommodationId} : 숙소 기본 정보 */
	@GetMapping("/{accommodationId:\\d+}")
	public ApiResponse<AccommodationDetailResponse> getDetail(
			@PathVariable("accommodationId") Long accommodationId) {
		return ApiResponse.ok(accommodationDetailQueryService.getDetail(accommodationId));
	}

	/** GET /api/accommodations/{accommodationId}/availability : 기간별 객실 예약 가능 여부·요금 */
	@GetMapping("/{accommodationId:\\d+}/availability")
	public ApiResponse<RoomAvailabilityDtos.AvailabilityResponse> getAvailability(
			@PathVariable("accommodationId") Long accommodationId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
		return ApiResponse.ok(roomAvailabilityQueryService.get(accommodationId, checkIn, checkOut));
	}
}
