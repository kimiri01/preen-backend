package com.preen.preen_backend.accommodation.controller;

import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.ListingStatusResponse;
import com.preen.preen_backend.accommodation.service.AdminAccommodationService;
import com.preen.preen_backend.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** 관리자 숙소 관리. /api/admin/** 는 SecurityConfig에서 ADMIN만 허용한다. */
@RestController
@RequestMapping("/api/admin/accommodations")
@RequiredArgsConstructor
public class AdminAccommodationController {

    private final AdminAccommodationService adminAccommodationService;

    @PostMapping("/{id}/approve")
    public ApiResponse<ListingStatusResponse> approve(@PathVariable Long id) {
        return ApiResponse.ok(adminAccommodationService.approve(id));
    }

    @PostMapping("/{id}/reject")
    public ApiResponse<ListingStatusResponse> reject(@PathVariable Long id) {
        return ApiResponse.ok(adminAccommodationService.reject(id));
    }

    @PostMapping("/{id}/suspend")
    public ApiResponse<ListingStatusResponse> suspend(@PathVariable Long id) {
        return ApiResponse.ok(adminAccommodationService.suspend(id));
    }

    @PostMapping("/{id}/unsuspend")
    public ApiResponse<ListingStatusResponse> unsuspend(@PathVariable Long id) {
        return ApiResponse.ok(adminAccommodationService.unsuspend(id));
    }
}
