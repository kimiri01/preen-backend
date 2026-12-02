
package com.preen.preen_backend.payment.dto;

import com.preen.preen_backend.payment.entity.Payment;

import java.math.BigDecimal;

public record PaymentPrepareResponse(
        Long paymentId,
        Long reservationId,
        String orderId,
        BigDecimal amount,
        String status
) {

    public static PaymentPrepareResponse from(Payment payment) {
        return new PaymentPrepareResponse(
                payment.getId(),
                payment.getReservationId(),
                payment.getOrderId(),
                payment.getAmount(),
                payment.getStatus().name()
        );
    }
}
