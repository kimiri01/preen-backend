package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.client.TossPaymentClient;
import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.entity.Payment.Status;
import com.preen.preen_backend.payment.entity.PaymentLog.EventType;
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
    private final PaymentLogCommandService paymentLogs;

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
            cancelAtToss(payment,refundAmount,reason);
        }
        refunds.save(Refund.completed(payment.getId(), refundAmount, penaltyAmount, reason, LocalDateTime.now(KST)));
    }

    @Override
    public boolean isApprovalInProgress(Long reservationId){
        return !payments.findByReservationIdAndStatusForUpdate(reservationId, Status.APPROVING).isEmpty();
    }

    /**
     * 승인됐지만 예약을 확정할 수 없는 결제를 위약금 없이 전액 취소한다. 호출한 쪽의 트랜잭션에서 실행된다.
     */
    public void refundInFull(Payment payment, String reason){
        cancelAtToss(payment, payment.getAmount(),reason);
        saveFullRefund(payment, reason);
    }

    /**
     * 토스에서 이미 취소된 결제의 기록만 맞춘다. 앞선 처리에서 토스 취소 후 DB가 롤백된 경우이다.
     */
    public void recordCanceledInFull(Payment payment, String reason){
        payment.markRefunded();
        saveFullRefund(payment, reason);
    }

    private void cancelAtToss(Payment payment, BigDecimal amount, String reason){
        try{
            tossPaymentClient.cancel(payment.getPaymentKey(), amount, reason, "cancel-" + payment.getId());
        } catch (BusinessException error){
            paymentLogs.record(payment.getId(), EventType.CANCEL_FAILED, error.getErrorCode().name());
            throw error;
        }
        paymentLogs.record(payment.getId(), EventType.CANCEL_DONE, null);
        payment.markRefunded();
    }

    private void saveFullRefund(Payment payment, String reason){
        refunds.save(Refund.completed(payment.getId(), payment.getAmount(), BigDecimal.ZERO, reason, LocalDateTime.now(KST)));
    }

}
