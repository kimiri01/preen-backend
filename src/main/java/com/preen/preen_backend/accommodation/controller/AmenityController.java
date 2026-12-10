package com.preen.preen_backend.accommodation.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.AmenityResponse;
import com.preen.preen_backend.accommodation.service.AccommodationQueryService;
import com.preen.preen_backend.common.response.ApiResponse;

import lombok.RequiredArgsConstructor;

/** 편의시설 목록 API. 카테고리·지역처럼 로그인 없이 조회한다. */
@RestController
@RequestMapping("/api/amenities")
@RequiredArgsConstructor
public class AmenityController {

	private final AccommodationQueryService accommodationQueryService;

	/** GET /api/amenities : 편의시설 목록 (호스트 숙소 등록·수정의 선택지) */
	@GetMapping
	public ApiResponse<List<AmenityResponse>> getAmenities() {
		return ApiResponse.ok(accommodationQueryService.getAmenities());
	}
}
