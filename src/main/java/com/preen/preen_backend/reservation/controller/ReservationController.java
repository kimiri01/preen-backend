package com.preen.preen_backend.reservation.controller;


import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.reservation.dto.ReservationDtos.*;
import com.preen.preen_backend.reservation.entity.Reservation.Status;
import com.preen.preen_backend.reservation.service.HostReservationQueryService;
import com.preen.preen_backend.reservation.service.ReservationCommandService;
import com.preen.preen_backend.reservation.service.ReservationQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;


@RestController
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationCommandService reservationCommandService;
    private final ReservationQueryService reservationQueryService;
    private final HostReservationQueryService hostReservationQueryService;

    /**
     * 예약 생성 (PENDING + 재고 선점). 응답의 holdExpiresAt까지 결제해야 한다.
     */
    @PostMapping("/api/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReservationResponse> create(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                   @Valid @RequestBody CreateRequest request) {
        return ApiResponse.ok(reservationCommandService.create(authUser.userId(), request));
    }

    @GetMapping("/api/reservations/me")
    public ApiResponse<PageResponse<ReservationSummaryResponse>> getMine(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                                                         @RequestParam(required = false) Status status,
                                                                                         @RequestParam(defaultValue = "0") int page,
                                                                                         @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(reservationQueryService.getMine(authUser.userId(), status, page, size));
    }




    /** 내 예약 상세. 예약 ID(숫자)로 조회한다. */
    @GetMapping("/api/reservations/{reservationId:\\d+}")
    public ApiResponse<ReservationResponse> getDetail(@AuthenticationPrincipal AuthenticatedUser  authUser,
                                                      @PathVariable("reservationId") Long reservationId) {
        return ApiResponse.ok(reservationQueryService.getDetail(authUser.userId(), reservationId));
    }


    /** 호스트 본인 숙소의 예약 목록. HOST 전용. */
    @GetMapping("/api/host/reservations")
    //@ModelAttribute를 쓰면 쿼리 파라미터 이름이 record 필드 이름과 같을 때 자동으로 채워집니다.

    public ApiResponse<PageResponse<HostReservationSummary>> getForHost(@AuthenticationPrincipal AuthenticatedUser  authUser,
                                                                     @ModelAttribute HostReservationSearch search,
                                                                     @RequestParam(defaultValue = "0") int page,
                                                                     @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(hostReservationQueryService.getForHost(authUser.userId(), search, page, size));
    }


    /** 호스트 본인 숙소의 예약 상세. HOST 전용. 예약 ID(숫자)로 조회한다. */
    @GetMapping("/api/host/reservations/{reservationId:\\d+}")
    public ApiResponse<HostReservationDetail> getDetailForHost(@AuthenticationPrincipal AuthenticatedUser authUser,
                                          @PathVariable("reservationId") Long reservationId){
        return ApiResponse.ok(hostReservationQueryService.getDetailForHost(authUser.userId(), reservationId));
    }

    /** 예약 취소. 결제된 예약이면 환불정책에 따라 환불하고, 응답의 refund에 환불 내역을 담는다. 본문은 없어도 된다. */
    @PostMapping("/api/reservations/{id}/cancel")
    public ApiResponse<ReservationResponse> cancel(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                   @PathVariable Long id,
                                                   @Valid @RequestBody(required = false) CancelRequest request) {
        return ApiResponse.ok(reservationCommandService.cancel(authUser.userId(), id, request));
    }


}
