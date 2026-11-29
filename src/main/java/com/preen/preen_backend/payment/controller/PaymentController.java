package com.preen.preen_backend.payment.controller;

import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmRequest;
import com.preen.preen_backend.payment.dto.PaymentDtos.PrepareRequest;
import com.preen.preen_backend.payment.dto.PaymentDtos.PrepareResponse;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmResponse;
import com.preen.preen_backend.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PaymentController {
    private final PaymentService paymentService;

    @PostMapping("/api/payments/prepare")
    public ResponseEntity<ApiResponse<PrepareResponse>> preparePayment(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody PrepareRequest request) {
        PrepareResponse response = paymentService.preparePayment(user.userId(), request.reservationId());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/api/payments/confirm")
    public ResponseEntity<ApiResponse<ConfirmResponse>> confirmPayment(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ConfirmRequest request) {
        ConfirmResponse response = paymentService.confirmPayment(user.userId(), request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
