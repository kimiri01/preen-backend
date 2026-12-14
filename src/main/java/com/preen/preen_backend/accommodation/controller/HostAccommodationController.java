package com.preen.preen_backend.accommodation.controller;



import com.preen.preen_backend.accommodation.service.HostAccommodationCommandService;
import com.preen.preen_backend.accommodation.service.HostAccommodationQueryService;
import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.*;
import com.preen.preen_backend.accommodation.dto.RefundDtos.*;

@RestController
@RequestMapping("/api/host/accommodations")
@RequiredArgsConstructor
public class HostAccommodationController {

    private final HostAccommodationCommandService hostAccommodationCommandService;
    private final HostAccommodationQueryService hostAccommodationQueryService;


    @PostMapping
    public ApiResponse<HostAccommodationDetail> create(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                       @Valid @RequestBody AccommodationCreateRequest request) {
        return ApiResponse.ok(hostAccommodationCommandService.create(authUser.userId(), request));
    }

    /**
     * 내 숙소 목록. 공개 상태(DRAFT·LISTED·HIDDEN)와 관계없이 모두 나온다.
     */
    @GetMapping
    public ApiResponse<List<HostAccommodationSummary>> getMine(@AuthenticationPrincipal AuthenticatedUser authUser) {
        return ApiResponse.ok(hostAccommodationQueryService.getMine(authUser.userId()));
    }


    /**
     * 내 숙소 상세. 공개 전이거나 숨긴 숙소도 보이고, 판매 중지 객실도 포함한다.
     */
    @GetMapping("/{id}")
    public ApiResponse<HostAccommodationDetail> getMyDetail(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                            @PathVariable Long id) {
        return ApiResponse.ok(hostAccommodationQueryService.getMyDetail(authUser.userId(), id));
    }


    /**
     * 숙소 세부사항 수정. 공개 상태는 바꾸지 않는다.
     */
    @PatchMapping("/{id}")
    public ApiResponse<HostAccommodationDetail> update(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                       @PathVariable Long id,
                                                       @Valid @RequestBody AccommodationUpdateRequest request) {
        return ApiResponse.ok(hostAccommodationCommandService.update(authUser.userId(), id, request));
    }

    //객실 등록
    @PostMapping("/{id}/rooms")
    public ApiResponse<RoomResponse> addRoom(@AuthenticationPrincipal AuthenticatedUser authUser,
                                             @PathVariable Long id,
                                             @Valid @RequestBody RoomCreateRequest request) {
        return ApiResponse.ok(hostAccommodationCommandService.addRoom(authUser.userId(), id, request));
    }


    /**
     * 객실 수정·판매 중지. 공개 중인 숙소의 마지막 판매 객실은 중지할 수 없다.
     */
    @PatchMapping("/{id}/rooms/{roomId}")
    public ApiResponse<RoomResponse> updateRoom(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                @PathVariable Long id,
                                                @PathVariable Long roomId,
                                                @Valid @RequestBody RoomUpdateRequest request) {
        return ApiResponse.ok(hostAccommodationCommandService.updateRoom(authUser.userId(), id, roomId, request));
    }

    /**
     * 객실 판매 상태 변경 (ACTIVE: 판매 중, INACTIVE: 판매 중지). 공개 중인 숙소의 마지막 판매 객실은 중지할 수 없다.
     */
    @PatchMapping("/{id}/rooms/{roomId}/status")
    public ApiResponse<RoomResponse> changeRoomStatus(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                      @PathVariable Long id,
                                                      @PathVariable Long roomId,
                                                      @Valid @RequestBody RoomStatusUpdateRequest request) {
        return ApiResponse.ok(hostAccommodationCommandService.changeRoomStatus(authUser.userId(), id, roomId, request));
    }


    @PutMapping("/{id}/refund-policy")
    public ApiResponse<RefundPolicyResponse> putRefundPolicy(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                             @PathVariable Long id,
                                                             @Valid @RequestBody RefundPolicyRequest request) {
        return ApiResponse.ok(hostAccommodationCommandService.putRefundPolicy(authUser.userId(), id, request));
    }

    @PostMapping("/{id}/review-request")
    public ApiResponse<ListingStatusResponse> requestReview(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                            @PathVariable Long id) {
        return ApiResponse.ok(hostAccommodationCommandService.requestReview(authUser.userId(), id));
    }

    /** 숨김 (LISTED → HIDDEN) */
    @PostMapping("/{id}/hide")
    public ApiResponse<ListingStatusResponse> hide(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                   @PathVariable Long id) {
        return ApiResponse.ok(hostAccommodationCommandService.hide(authUser.userId(), id));
    }

    /** 다시 공개 (HIDDEN → LISTED) */
    @PostMapping("/{id}/show")
    public ApiResponse<ListingStatusResponse> show(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                   @PathVariable Long id) {
        return ApiResponse.ok(hostAccommodationCommandService.show(authUser.userId(), id));
    }


}
