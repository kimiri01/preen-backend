package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.payment.entity.PaymentLog;
import com.preen.preen_backend.payment.entity.PaymentLog.EventType;
import com.preen.preen_backend.payment.repository.PaymentLogRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 토스 승인·취소 결과를 payment_logs에 남긴다.
 *
 * 결제 트랜잭션이 끝난 뒤(커밋이든 롤백이든) 별도 트랜잭션으로 저장한다.
 * - 롤백돼도 "취소 실패" 같은 기록은 남아야 한다.
 * - 결제 트랜잭션 안에서 새 트랜잭션을 열면, 결제 행을 잠근 바깥 트랜잭션과
 *   payment_logs의 외래키 확인이 서로를 기다려 멈출 수 있다.
 */
@Slf4j
@Service
public class PaymentLogCommandService {
    private final PaymentLogRepository paymentLogs;
    private final TransactionTemplate newTransaction;

    public PaymentLogCommandService(PaymentLogRepository paymentLogs, PlatformTransactionManager transactionManager) {
        this.paymentLogs = paymentLogs;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** 기록을 예약한다. 진행 중인 트랜잭션이 있으면 그것이 끝난 뒤, 없으면 바로 저장한다. */
    public void record(Long paymentId, EventType eventType, String responseCode) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            save(paymentId, eventType, responseCode);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                save(paymentId, eventType, responseCode);
            }
        });
    }

    private void save(Long paymentId, EventType eventType, String responseCode) {
        try {
            newTransaction.executeWithoutResult(tx ->
                    paymentLogs.save(PaymentLog.of(paymentId, eventType, responseCode)));
        } catch (RuntimeException e) {
            // 기록 실패가 결제·취소 결과를 바꾸면 안 되므로 서버 로그만 남긴다.
            log.error("결제 로그 저장 실패 paymentId={} eventType={}", paymentId, eventType, e);
        }
    }
}
