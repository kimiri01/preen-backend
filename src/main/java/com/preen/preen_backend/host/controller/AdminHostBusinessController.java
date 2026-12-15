package com.preen.preen_backend.host.controller;

import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.host.dto.HostDtos.AdminBusinessResponse;
import com.preen.preen_backend.host.dto.HostDtos.RejectRequest;
import com.preen.preen_backend.host.entity.HostBusiness;
import com.preen.preen_backend.host.service.AdminHostBusinessCommandService;
import com.preen.preen_backend.host.service.AdminHostBusinessQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** 관리자 사업자 심사 API. /api/admin/** 는 ADMIN만 호출할 수 있다. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/host-businesses")
public class AdminHostBusinessController {

    private final AdminHostBusinessQueryService queryService;
    private final AdminHostBusinessCommandService commandService;

    /** 상태별 신청 목록 (기본: 심사 대기). */
    @GetMapping
    public ApiResponse<PageResponse<AdminBusinessResponse>> getBusinesses(
            @RequestParam(defaultValue = "PENDING") HostBusiness.ApprovalStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(queryService.getBusinesses(status, page, size));
    }

    /** 신청 상세. */
    @GetMapping("/{businessId:\\d+}")
    public ApiResponse<AdminBusinessResponse> getBusiness(@PathVariable("businessId") Long businessId) {
        return ApiResponse.ok(queryService.getBusiness(businessId));
    }

    /** 승인. 신청자에게 재로그인 안내 메일을 보낸다. */
    @PostMapping("/{businessId:\\d+}/approve")
    public ApiResponse<AdminBusinessResponse> approve(@PathVariable("businessId") Long businessId) {
        return ApiResponse.ok(commandService.approve(businessId));
    }

    /** 반려. 사유를 저장하고 메일로도 알린다. */
    @PostMapping("/{businessId:\\d+}/reject")
    public ApiResponse<AdminBusinessResponse> reject(@PathVariable("businessId") Long businessId,
                                                     @Valid @RequestBody RejectRequest request) {
        return ApiResponse.ok(commandService.reject(businessId, request.reason()));
    }
}
