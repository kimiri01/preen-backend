package com.preen.preen_backend.payment.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.payment.entity.PaymentLog;
import com.preen.preen_backend.payment.entity.PaymentLog.EventType;
import com.preen.preen_backend.payment.repository.PaymentLogRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 결제 로그를 결제 트랜잭션이 끝난 뒤 따로 저장하는 PaymentLogCommandService 단위 테스트. */
class PaymentLogCommandServiceTest {
    private final PaymentLogRepository repository = mock(PaymentLogRepository.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final PaymentLogCommandService service;

    PaymentLogCommandServiceTest() {
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        service = new PaymentLogCommandService(repository, transactionManager);
    }

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("트랜잭션이 없으면 바로 저장한다")
    void savesImmediatelyWithoutTransaction() {
        service.record(5L, EventType.CANCEL_DONE, null);

        PaymentLog saved = savedLog();
        assertEquals(5L, saved.getPaymentId());
        assertEquals(EventType.CANCEL_DONE, saved.getEventType());
    }

    @Test
    @DisplayName("트랜잭션 안에서는 끝난 뒤에 저장하고, 롤백돼도 저장한다")
    void savesAfterRollback() {
        TransactionSynchronizationManager.initSynchronization();

        service.record(5L, EventType.CANCEL_FAILED, "PAYMENT_TOSS_CANCEL_FAILED");
        verify(repository, never()).save(any());

        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }

        PaymentLog saved = savedLog();
        assertEquals(EventType.CANCEL_FAILED, saved.getEventType());
        assertEquals("PAYMENT_TOSS_CANCEL_FAILED", saved.getResponseCode());
    }

    @Test
    @DisplayName("로그 저장이 실패해도 예외를 밖으로 던지지 않는다")
    void saveFailureIsSwallowed() {
        when(repository.save(any())).thenThrow(new IllegalStateException("DB 오류"));

        assertDoesNotThrow(() -> service.record(5L, EventType.CONFIRM_DONE, null));
    }

    private PaymentLog savedLog() {
        ArgumentCaptor<PaymentLog> captor = ArgumentCaptor.forClass(PaymentLog.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }
}
