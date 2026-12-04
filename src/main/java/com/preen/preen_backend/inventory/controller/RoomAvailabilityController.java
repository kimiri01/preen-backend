package com.preen.preen_backend.inventory.controller;

import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.inventory.dto.RoomAvailabilityDtos;
import com.preen.preen_backend.inventory.service.RoomAvailabilityQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * 숙소 상세의 기간별 객실 예약 가능 여부·요금 API.
 * URL은 숙소 상세 아래(/api/accommodations/...)에 두어 프론트 경로는 그대로이고,
 * 로그인 없이 여는 설정은 /api/accommodations/** 를 여는 AccommodationSecurityRules를 따른다.
 */
@RestController
@RequestMapping("/api/accommodations")
@RequiredArgsConstructor
public class RoomAvailabilityController {

    private final RoomAvailabilityQueryService roomAvailabilityQueryService;

    /** GET /api/accommodations/{accommodationId}/availability : 기간별 객실 예약 가능 여부·요금 */
    @GetMapping("/{accommodationId:\\d+}/availability")
    public ApiResponse<RoomAvailabilityDtos.AvailabilityResponse> getAvailability(
            @PathVariable("accommodationId") Long accommodationId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
        return ApiResponse.ok(roomAvailabilityQueryService.get(accommodationId, checkIn, checkOut));
    }
}
