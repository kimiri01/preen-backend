package com.preen.preen_backend.payment.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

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

    public record ConfirmRequest(
            @NotBlank @Pattern(regexp = "[a-zA-Z0-9_=-]{6,64}") String orderId,
            @NotBlank @Size(max = 200) String paymentKey,
            @NotNull @Positive @Digits(integer = 10, fraction = 0) BigDecimal amount
    ) {}

    public record ConfirmResponse(
            long reservationId,
            String orderId,
            BigDecimal amount,
            String reservationStatus,
            OffsetDateTime approvedAt
    ) {}
}
