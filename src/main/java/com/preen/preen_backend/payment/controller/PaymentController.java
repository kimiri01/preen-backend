package com.preen.preen_backend.payment.controller;

import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmRequest;
import com.preen.preen_backend.payment.dto.PaymentDtos.PrepareRequest;
import com.preen.preen_backend.payment.dto.PaymentDtos.PrepareResponse;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmResponse;
import com.preen.preen_backend.payment.service.PaymentCommandService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PaymentController {
    private final PaymentCommandService paymentCommandService;

    @PostMapping("/api/payments/prepare")
    public ApiResponse<PrepareResponse> preparePayment(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody PrepareRequest request) {
        PrepareResponse response = paymentCommandService.preparePayment(user.userId(), request.reservationId());
        return ApiResponse.ok(response);
    }

    @PostMapping("/api/payments/confirm")
    public ApiResponse<ConfirmResponse> confirmPayment(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ConfirmRequest request) {
        ConfirmResponse response = paymentCommandService.confirmPayment(user.userId(), request);
        return ApiResponse.ok(response);
    }
}
