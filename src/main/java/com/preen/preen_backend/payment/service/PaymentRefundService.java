package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.payment.client.TossPaymentClient;
import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.entity.Payment.Status;
import com.preen.preen_backend.payment.entity.Refund;
import com.preen.preen_backend.payment.repository.PaymentRepository;
import com.preen.preen_backend.payment.repository.RefundRepository;
import com.preen.preen_backend.reservation.service.PaymentRefunder;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 예약 취소 때 토스 결제를 취소하고 환불 기록을 남긴다. */
@Service
@RequiredArgsConstructor
public class PaymentRefundService implements PaymentRefunder {
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final TossPaymentClient tossPaymentClient;

    @Override
    @Transactional
    public void refund(Long reservationId, BigDecimal refundAmount, BigDecimal penaltyAmount, String reason) {
        Payment payment = payments.findFirstByReservationIdAndStatusOrderByIdDesc(reservationId, Status.PAID)
                .orElse(null);
        if (payment == null) {
            return;
        }

        boolean hasRefund = refundAmount.signum() > 0;
        if (hasRefund) {
            tossPaymentClient.cancel(payment.getPaymentKey(), refundAmount, reason, "cancel-" + payment.getId());
            payment.markRefunded();
        }
        refunds.save(Refund.completed(payment.getId(), refundAmount, penaltyAmount, reason, LocalDateTime.now(KST)));
    }
}
