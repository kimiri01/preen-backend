package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 결과를 모르는 결제(APPROVING)를 주기적으로 토스에 조회해 정리하는 대사 스케줄러.
 * 서버가 여러 대여도 예약, 결제 행을 잠그고 상태를 다시 확인하므로 중복 처리되지 않는다.
 */

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentReconciliationScheduler {

    private final PaymentRepository payments;
    private final PaymentCommandService paymentCommandService;

    @Scheduled(fixedDelayString = "${app.payment.reconcile-interval-ms:60000}",
            initialDelayString = "${app.payment.reconcile-interval-ms:60000}")
    public void reconcileApprovingPayments() {
        for (Long paymentId : payments.findIdsByStatus(Payment.Status.APPROVING)) {
            try {
                paymentCommandService.reconcileApproval(paymentId);
            } catch (RuntimeException e) {
                log.error("결제 대사 실패 paymentId={}", paymentId, e);
            }
        }
    }
}
