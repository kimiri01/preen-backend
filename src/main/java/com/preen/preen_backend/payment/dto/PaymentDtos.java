package com.preen.preen_backend.payment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public final class PaymentDtos {
    private PaymentDtos() {}

    public record PrepareRequest(
            @NotNull @Positive Long reservationId
    ) {}

    public record PrepareResponse(
            String orderId,
            BigDecimal amount,
            String orderName
    ) {}
}
