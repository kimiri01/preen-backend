package com.preen.preen_backend.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.client.TossPaymentClient;
import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.entity.Payment.Status;
import com.preen.preen_backend.payment.entity.PaymentLog.EventType;
import com.preen.preen_backend.payment.entity.Refund;
import com.preen.preen_backend.payment.exception.PaymentErrorCode;
import com.preen.preen_backend.payment.repository.PaymentRepository;
import com.preen.preen_backend.payment.repository.RefundRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/** 예약 취소 때 토스 결제를 취소하고 환불 기록을 남기는 PaymentRefundService 단위 테스트. */
class PaymentRefundServiceTest {
    private static final long RESERVATION_ID = 2L;
    private static final long PAYMENT_ID = 5L;
    private static final BigDecimal AMOUNT = new BigDecimal("240000");

    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final RefundRepository refunds = mock(RefundRepository.class);
    private final TossPaymentClient toss = mock(TossPaymentClient.class);
    private final PaymentLogCommandService paymentLogs = mock(PaymentLogCommandService.class);
    private final PaymentRefundService service = new PaymentRefundService(payments, refunds, toss, paymentLogs);
    private final Payment payment = Payment.prepareTossPayment(RESERVATION_ID, "order-123", AMOUNT);

    @BeforeEach
    void setUp() {
        payment.markPaid("payment-key", LocalDateTime.now().minusDays(1));
        ReflectionTestUtils.setField(payment, "id", PAYMENT_ID);
        when(payments.findFirstByReservationIdAndStatusOrderByIdDesc(RESERVATION_ID, Status.PAID))
                .thenReturn(Optional.of(payment));
    }

    @Test
    @DisplayName("환불액이 있으면 결제 ID로 만든 멱등키로 토스를 취소하고 REFUNDED로 바꾼 뒤 기록한다")
    void cancelsTossPaymentAndRecordsRefund() {
        service.refund(RESERVATION_ID, new BigDecimal("120000"), new BigDecimal("120000"), "일정 변경");

        verify(toss).cancel("payment-key", new BigDecimal("120000"), "일정 변경", "cancel-" + PAYMENT_ID);
        assertEquals(Status.REFUNDED, payment.getStatus());
        Refund saved = savedRefund();
        assertEquals(PAYMENT_ID, saved.getPaymentId());
        assertEquals(0, new BigDecimal("120000").compareTo(saved.getAmount()));
        assertEquals(0, new BigDecimal("120000").compareTo(saved.getPenaltyAmount()));
        assertEquals(Refund.Status.COMPLETED, saved.getStatus());
        verify(paymentLogs).record(PAYMENT_ID, EventType.CANCEL_DONE, null);
    }

    @Test
    @DisplayName("환불액이 0원이면 토스를 부르지 않고 위약금만 기록한다")
    void zeroRefundSkipsToss() {
        service.refund(RESERVATION_ID, BigDecimal.ZERO, AMOUNT, "사용자 취소");

        verifyNoInteractions(toss, paymentLogs);
        assertEquals(Status.PAID, payment.getStatus());
        assertEquals(0, AMOUNT.compareTo(savedRefund().getPenaltyAmount()));
    }

    @Test
    @DisplayName("PAID 결제가 없으면 아무것도 하지 않는다")
    void noPaidPaymentDoesNothing() {
        when(payments.findFirstByReservationIdAndStatusOrderByIdDesc(RESERVATION_ID, Status.PAID))
                .thenReturn(Optional.empty());

        service.refund(RESERVATION_ID, new BigDecimal("120000"), new BigDecimal("120000"), "사용자 취소");

        verifyNoInteractions(toss);
        verify(refunds, never()).save(any());
    }

    @Test
    @DisplayName("토스 취소가 실패하면 예외를 그대로 던지고 환불은 기록하지 않지만 실패 로그는 남긴다")
    void tossFailurePropagates() {
        doThrow(new BusinessException(PaymentErrorCode.PAYMENT_TOSS_CANCEL_FAILED))
                .when(toss).cancel(any(), any(), any(), any());

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.refund(RESERVATION_ID, AMOUNT, BigDecimal.ZERO, "사용자 취소"));

        assertEquals(PaymentErrorCode.PAYMENT_TOSS_CANCEL_FAILED, error.getErrorCode());
        assertEquals(Status.PAID, payment.getStatus());
        verify(refunds, never()).save(any());
        verify(paymentLogs).record(PAYMENT_ID, EventType.CANCEL_FAILED, "PAYMENT_TOSS_CANCEL_FAILED");
    }

    @Test
    @DisplayName("확정할 수 없는 승인 결제는 위약금 없이 전액 취소하고 기록한다")
    void refundInFullCancelsWholeAmount() {
        service.refundInFull(payment, "예약 확정 불가로 결제 취소");

        verify(toss).cancel("payment-key", AMOUNT, "예약 확정 불가로 결제 취소", "cancel-" + PAYMENT_ID);
        assertEquals(Status.REFUNDED, payment.getStatus());
        Refund saved = savedRefund();
        assertEquals(0, AMOUNT.compareTo(saved.getAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(saved.getPenaltyAmount()));
    }

    @Test
    @DisplayName("토스에서 이미 취소된 결제는 토스를 다시 부르지 않고 환불 기록만 남긴다")
    void recordCanceledInFullSkipsToss() {
        service.recordCanceledInFull(payment, "예약 확정 불가로 결제 취소");

        verifyNoInteractions(toss);
        assertEquals(Status.REFUNDED, payment.getStatus());
        assertEquals(0, AMOUNT.compareTo(savedRefund().getAmount()));
    }

    @Test
    @DisplayName("APPROVING 결제가 있으면 승인 진행 중으로 본다")
    void approvalInProgressWhenApprovingPaymentExists() {
        when(payments.findByReservationIdAndStatusForUpdate(RESERVATION_ID, Status.APPROVING))
                .thenReturn(List.of(payment))
                .thenReturn(List.of());

        assertTrue(service.isApprovalInProgress(RESERVATION_ID));
        assertFalse(service.isApprovalInProgress(RESERVATION_ID));
    }

    private Refund savedRefund() {
        ArgumentCaptor<Refund> captor = ArgumentCaptor.forClass(Refund.class);
        verify(refunds).save(captor.capture());
        return captor.getValue();
    }
}
