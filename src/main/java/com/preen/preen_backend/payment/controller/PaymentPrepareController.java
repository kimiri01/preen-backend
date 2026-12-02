
package com.preen.preen_backend.payment.controller;

import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.payment.dto.PaymentPrepareResponse;
import com.preen.preen_backend.payment.service.PaymentPrepareCommandService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 예약에 대한 결제 준비 API를 제공한다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/reservations")
public class PaymentPrepareController {

    private final PaymentPrepareCommandService paymentPrepareCommandService;

    /**
     * 로그인 사용자의 예약에 대한 결제 준비 정보를 반환한다.
     */
    @PostMapping("/{reservationId}/payments/prepare")
    public ApiResponse<PaymentPrepareResponse> prepare(
            @PathVariable("reservationId") Long reservationId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ApiResponse.ok(
                PaymentPrepareResponse.from(
                        paymentPrepareCommandService.prepare(
                                reservationId,
                                user.userId()
                        )
                )
        );
    }
}
