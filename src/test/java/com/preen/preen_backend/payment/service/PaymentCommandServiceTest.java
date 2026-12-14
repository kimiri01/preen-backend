package com.preen.preen_backend.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.client.TossPaymentClient;
import com.preen.preen_backend.payment.client.TossPaymentClient.Approval;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmRequest;
import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.entity.Payment.Status;
import com.preen.preen_backend.payment.entity.PaymentLog.EventType;
import com.preen.preen_backend.payment.exception.PaymentErrorCode;
import com.preen.preen_backend.payment.repository.PaymentRepository;
import com.preen.preen_backend.payment.repository.PaymentReservationRepository;
import com.preen.preen_backend.payment.repository.PaymentReservationRepository.PaymentReservation;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 결제 승인(APPROVING 선저장 → 토스 호출 → 결과 반영)과 대사 처리 단위 테스트.
 * TransactionTemplate은 콜백을 바로 실행하는 가짜로 바꿔 DB 없이 흐름만 검사한다.
 */
class PaymentCommandServiceTest {
    /** 서비스가 한국 시간으로 만료를 판단하므로 테스트도 한국 시간으로 만든다 (CI 서버는 UTC). */
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final long USER_ID = 1L;
    private static final long RESERVATION_ID = 2L;
    private static final long PAYMENT_ID = 9L;
    private static final BigDecimal AMOUNT = new BigDecimal("120000");
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final PaymentReservationRepository reservations = mock(PaymentReservationRepository.class);
    private final TossPaymentClient toss = mock(TossPaymentClient.class);
    private final PaymentLogCommandService paymentLogs = mock(PaymentLogCommandService.class);
    private final PaymentRefundService paymentRefundService = mock(PaymentRefundService.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final PaymentCommandService service = new PaymentCommandService(
            reservations, payments, toss, paymentLogs, paymentRefundService, transactionTemplate);
    private final Payment payment = Payment.prepareTossPayment(RESERVATION_ID, "order-123", AMOUNT);
    private final ConfirmRequest request = new ConfirmRequest(payment.getOrderId(), "payment-key", AMOUNT);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(payment, "id", PAYMENT_ID);
        when(transactionTemplate.execute(any())).thenAnswer(call ->
                ((TransactionCallback<?>) call.getArgument(0)).doInTransaction(null));
        when(payments.findReservationIdByOrderId(request.orderId())).thenReturn(Optional.of(RESERVATION_ID));
        when(payments.findByOrderIdForUpdate(request.orderId())).thenReturn(Optional.of(payment));
        when(payments.findById(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(reservations.findUserId(RESERVATION_ID)).thenReturn(Optional.of(USER_ID));
        when(reservations.findOwnedReservationForUpdate(RESERVATION_ID, USER_ID))
                .thenReturn(Optional.of(reservation("PENDING", LocalDateTime.now(KST).plusMinutes(10))));
        when(reservations.findHeldInventoryIds(RESERVATION_ID)).thenReturn(List.of(3L));
        when(payments.findFirstByReservationIdAndStatusOrderByIdDesc(RESERVATION_ID, Status.READY))
                .thenAnswer(call -> Optional.of(payment).filter(row -> row.getStatus() == Status.READY));
        when(payments.existsByReservationIdAndStatus(RESERVATION_ID, Status.APPROVING))
                .thenAnswer(call -> payment.getStatus() == Status.APPROVING);
    }

    // ---------- 고객 승인 ----------

    @Test
    @DisplayName("토스를 부르기 전에 APPROVING과 결제 키를 저장하고, 승인되면 PAID로 바꿔 예약을 확정한다")
    void savesApprovingBeforeCallingTossThenConfirms() {
        when(toss.confirm(request)).thenAnswer(call -> {
            assertEquals(Status.APPROVING, payment.getStatus());
            assertEquals(request.paymentKey(), payment.getPaymentKey());
            return approval("DONE");
        });

        assertEquals("CONFIRMED", service.confirmPayment(USER_ID, request).reservationStatus());

        assertEquals(Status.PAID, payment.getStatus());
        verify(transactionTemplate, times(2)).execute(any());
        verify(reservations).confirmReservation(RESERVATION_ID, USER_ID, List.of(3L));
        verify(paymentLogs).record(PAYMENT_ID, EventType.CONFIRM_DONE, null);
    }

    @Test
    @DisplayName("토스가 거절하면 FAILED로 두고, 새 주문으로 다시 결제할 수 있다")
    void confirmedRejectionAllowsNewOrder() {
        when(toss.confirm(request)).thenThrow(new BusinessException(PaymentErrorCode.PAYMENT_TOSS_REJECTED));
        when(payments.save(any(Payment.class))).thenAnswer(call -> call.getArgument(0));

        assertError(PaymentErrorCode.PAYMENT_TOSS_REJECTED, () -> service.confirmPayment(USER_ID, request));

        assertEquals(Status.FAILED, payment.getStatus());
        verify(paymentLogs).record(PAYMENT_ID, EventType.CONFIRM_REJECTED, "PAYMENT_TOSS_REJECTED");
        assertNotEquals(request.orderId(), service.preparePayment(USER_ID, RESERVATION_ID).orderId());
    }

    @Test
    @DisplayName("결과를 모르면 APPROVING으로 남겨 새 결제를 막고, 같은 키로 다시 시도하면 승인 대신 조회한다")
    void unknownResultStaysApprovingUntilLookupFindsApproval() {
        when(toss.confirm(request))
                .thenThrow(new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE));
        when(toss.lookupPayment(request)).thenReturn(approval("DONE"));

        assertError(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE, () -> service.confirmPayment(USER_ID, request));
        assertEquals(Status.APPROVING, payment.getStatus());
        assertEquals(request.paymentKey(), payment.getPaymentKey());
        verify(paymentLogs).record(PAYMENT_ID, EventType.CONFIRM_UNKNOWN, "PAYMENT_TOSS_RESULT_UNAVAILABLE");
        assertError(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE,
                () -> service.preparePayment(USER_ID, RESERVATION_ID));

        ConfirmRequest differentKey = new ConfirmRequest(request.orderId(), "different-key", AMOUNT);
        assertError(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE,
                () -> service.confirmPayment(USER_ID, differentKey));
        verify(toss, never()).confirm(differentKey);
        verify(payments, never()).save(any(Payment.class));

        assertEquals("CONFIRMED", service.confirmPayment(USER_ID, request).reservationStatus());
        assertEquals(Status.PAID, payment.getStatus());
        verify(toss).confirm(request);
        verify(toss).lookupPayment(request);
        verify(reservations).confirmReservation(RESERVATION_ID, USER_ID, List.of(3L));
    }

    @Test
    @DisplayName("APPROVING 결제는 결제 제한 시간이 지났어도 다시 시도하면 토스에 조회해 확정한다")
    void approvingRetryAfterHoldExpiredStillConfirms() {
        payment.startApproval(request.paymentKey());
        when(reservations.findOwnedReservationForUpdate(RESERVATION_ID, USER_ID))
                .thenReturn(Optional.of(reservation("PENDING", LocalDateTime.now(KST).minusMinutes(1))));
        when(toss.lookupPayment(request)).thenReturn(approval("DONE"));

        assertEquals("CONFIRMED", service.confirmPayment(USER_ID, request).reservationStatus());

        verify(toss, never()).confirm(any());
        verify(reservations).confirmReservation(RESERVATION_ID, USER_ID, List.of(3L));
    }

    @Test
    @DisplayName("토스에서 승인됐지만 객실 선점이 없으면 예약을 확정하지 않고 전액 취소한다")
    void approvedWithoutHoldRefundsInFull() {
        payment.startApproval(request.paymentKey());
        when(reservations.findHeldInventoryIds(RESERVATION_ID)).thenReturn(List.of());
        when(toss.lookupPayment(request)).thenReturn(approval("DONE"));

        assertError(PaymentErrorCode.PAYMENT_HOLD_UNAVAILABLE, () -> service.confirmPayment(USER_ID, request));

        verify(paymentRefundService).refundInFull(eq(payment), anyString());
        verify(reservations, never()).confirmReservation(anyLong(), anyLong(), any());
    }

    @Test
    void amountMismatchStopsBeforeTossApproval() {
        ConfirmRequest wrongAmount = new ConfirmRequest(request.orderId(), request.paymentKey(), AMOUNT.add(BigDecimal.ONE));

        assertError(PaymentErrorCode.PAYMENT_INVALID_AMOUNT, () -> service.confirmPayment(USER_ID, wrongAmount));

        assertEquals(Status.READY, payment.getStatus());
        verifyNoInteractions(toss);
    }

    @Test
    void expiredReservationStopsBeforeTossApproval() {
        when(reservations.findOwnedReservationForUpdate(RESERVATION_ID, USER_ID))
                .thenReturn(Optional.of(reservation("PENDING", LocalDateTime.now(KST).minusMinutes(1))));

        assertError(PaymentErrorCode.PAYMENT_RESERVATION_EXPIRED, () -> service.confirmPayment(USER_ID, request));

        assertEquals(Status.READY, payment.getStatus());
        verifyNoInteractions(toss);
    }

    @Test
    void differentOwnerCannotApproveOrder() {
        long otherUserId = USER_ID + 1;
        when(reservations.findOwnedReservationForUpdate(RESERVATION_ID, otherUserId)).thenReturn(Optional.empty());

        assertError(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND, () -> service.confirmPayment(otherUserId, request));

        verify(payments, never()).findByOrderIdForUpdate(request.orderId());
        verifyNoInteractions(toss);
    }

    @Test
    void paidOrderReturnsExistingResultWithoutCallingTossAgain() {
        LocalDateTime approvedAt = LocalDateTime.of(2026, 12, 2, 10, 30);
        payment.markPaid(request.paymentKey(), approvedAt);
        when(reservations.findOwnedReservationForUpdate(RESERVATION_ID, USER_ID))
                .thenReturn(Optional.of(reservation("CONFIRMED", LocalDateTime.now(KST).minusMinutes(1))));

        var response = service.confirmPayment(USER_ID, request);

        assertEquals(RESERVATION_ID, response.reservationId());
        assertEquals(request.orderId(), response.orderId());
        assertEquals(0, AMOUNT.compareTo(response.amount()));
        assertEquals("CONFIRMED", response.reservationStatus());
        assertEquals(approvedAt, response.approvedAt().toLocalDateTime());
        verify(reservations, never()).confirmReservation(RESERVATION_ID, USER_ID, List.of(3L));
        verifyNoInteractions(toss);
    }

    // ---------- 대사 ----------

    @Test
    @DisplayName("대사: APPROVING 결제가 토스에서 승인됐으면 예약을 확정한다")
    void reconcileConfirmsApprovedPayment() {
        payment.startApproval(request.paymentKey());
        when(toss.lookupPayment(request)).thenReturn(approval("DONE"));

        service.reconcileApproval(PAYMENT_ID);

        assertEquals(Status.PAID, payment.getStatus());
        verify(reservations).confirmReservation(RESERVATION_ID, USER_ID, List.of(3L));
    }

    @Test
    @DisplayName("대사: 토스에서 결제가 끝나지 않았으면 FAILED로 바꾼다")
    void reconcileMarksAbortedPaymentFailed() {
        payment.startApproval(request.paymentKey());
        when(toss.lookupPayment(request)).thenReturn(approval("EXPIRED"));

        service.reconcileApproval(PAYMENT_ID);

        assertEquals(Status.FAILED, payment.getStatus());
        verify(paymentLogs).record(PAYMENT_ID, EventType.CONFIRM_REJECTED, "PAYMENT_TOSS_REJECTED");
        verify(reservations, never()).confirmReservation(anyLong(), anyLong(), any());
    }

    @Test
    @DisplayName("대사: 토스에서 이미 취소된 결제는 다시 취소하지 않고 환불 기록만 맞춘다")
    void reconcileRecordsAlreadyCanceledPayment() {
        payment.startApproval(request.paymentKey());
        when(toss.lookupPayment(request)).thenReturn(approval("CANCELED"));

        service.reconcileApproval(PAYMENT_ID);

        verify(paymentRefundService).recordCanceledInFull(eq(payment), anyString());
        verify(paymentRefundService, never()).refundInFull(any(), any());
    }

    @Test
    @DisplayName("대사: 아직 결과를 알 수 없으면 아무것도 바꾸지 않고 다음 주기를 기다린다")
    void reconcileLeavesUnknownResultForNextRun() {
        payment.startApproval(request.paymentKey());
        when(toss.lookupPayment(request))
                .thenThrow(new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE))
                .thenReturn(approval("IN_PROGRESS"));

        service.reconcileApproval(PAYMENT_ID);
        service.reconcileApproval(PAYMENT_ID);

        assertEquals(Status.APPROVING, payment.getStatus());
        verify(transactionTemplate, never()).execute(any());
        verifyNoInteractions(paymentLogs);
    }

    @Test
    @DisplayName("대사: 이미 정리된 결제는 토스에 조회하지 않는다")
    void reconcileSkipsSettledPayment() {
        service.reconcileApproval(PAYMENT_ID);

        verifyNoInteractions(toss);
    }

    private Approval approval(String status) {
        return new Approval(request.orderId(), request.paymentKey(), AMOUNT, status,
                OffsetDateTime.parse("2026-12-02T10:30:00+09:00"));
    }

    private static PaymentReservation reservation(String status, LocalDateTime holdExpiresAt) {
        return new PaymentReservation("reservation-2", AMOUNT, status, holdExpiresAt, 1);
    }

    private void assertError(PaymentErrorCode expected, Runnable action) {
        BusinessException error = assertThrows(BusinessException.class, action::run);
        assertEquals(expected, error.getErrorCode());
    }
}
