package com.preen.preen_backend.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
import org.junit.jupiter.api.Test;

class PaymentCommandServiceTest {
    /** 서비스가 한국 시간으로 만료를 판단하므로 테스트도 한국 시간으로 만든다 (CI 서버는 UTC). */
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final long USER_ID = 1L;
    private static final long RESERVATION_ID = 2L;
    private static final BigDecimal AMOUNT = new BigDecimal("120000");
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final PaymentReservationRepository reservations = mock(PaymentReservationRepository.class);
    private final TossPaymentClient toss = mock(TossPaymentClient.class);
    private final PaymentLogCommandService paymentLogs = mock(PaymentLogCommandService.class);
    private final PaymentCommandService service =
            new PaymentCommandService(reservations, payments, toss, paymentLogs);
    private final Payment payment = Payment.prepareTossPayment(RESERVATION_ID, "order-123", AMOUNT);
    private final ConfirmRequest request = new ConfirmRequest(payment.getOrderId(), "payment-key", AMOUNT);

    @BeforeEach
    void setUp() {
        when(payments.findReservationIdByOrderId(request.orderId())).thenReturn(Optional.of(RESERVATION_ID));
        when(payments.findByOrderIdForUpdate(request.orderId())).thenReturn(Optional.of(payment));
        when(reservations.findOwnedReservationForUpdate(RESERVATION_ID, USER_ID))
                .thenReturn(Optional.of(new PaymentReservation("reservation-2", AMOUNT,
                        "PENDING", LocalDateTime.now(KST).plusMinutes(10), 1)));
        when(reservations.findHeldInventoryIds(RESERVATION_ID)).thenReturn(List.of(3L));
        when(payments.findFirstByReservationIdAndStatusOrderByIdDesc(RESERVATION_ID, Status.READY))
                .thenAnswer(call -> Optional.of(payment).filter(row -> row.getStatus() == Status.READY));
    }

    @Test
    void confirmedRejectionAllowsNewOrder() {
        when(toss.confirm(request)).thenThrow(new BusinessException(PaymentErrorCode.PAYMENT_TOSS_REJECTED));
        when(payments.save(any(Payment.class))).thenAnswer(call -> call.getArgument(0));

        assertError(PaymentErrorCode.PAYMENT_TOSS_REJECTED, () -> service.confirmPayment(USER_ID, request));

        assertEquals(Status.FAILED, payment.getStatus());
        verify(paymentLogs).record(payment.getId(), EventType.CONFIRM_REJECTED, "PAYMENT_TOSS_REJECTED");
        assertNotEquals(request.orderId(), service.preparePayment(USER_ID, RESERVATION_ID).orderId());
    }

    @Test
    void unknownResultBlocksNewPaymentUntilOriginalApprovalIsFound() {
        when(toss.confirm(request))
                .thenThrow(new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE));
        when(toss.lookupCompletedPayment(request))
                .thenReturn(new Approval(request.orderId(), request.paymentKey(), AMOUNT, "DONE", OffsetDateTime.now()));

        assertError(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE, () -> service.confirmPayment(USER_ID, request));
        assertEquals(Status.READY, payment.getStatus());
        assertEquals(request.paymentKey(), payment.getPaymentKey());
        verify(paymentLogs).record(payment.getId(), EventType.CONFIRM_UNKNOWN, "PAYMENT_TOSS_RESULT_UNAVAILABLE");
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
        verify(toss).lookupCompletedPayment(request);
        verify(reservations).confirmReservation(RESERVATION_ID, USER_ID, List.of(3L));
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
                .thenReturn(Optional.of(new PaymentReservation("reservation-2", AMOUNT,
                        "PENDING", LocalDateTime.now(KST).minusMinutes(1), 1)));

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
                .thenReturn(Optional.of(new PaymentReservation("reservation-2", AMOUNT,
                        "CONFIRMED", LocalDateTime.now(KST).minusMinutes(1), 1)));

        var response = service.confirmPayment(USER_ID, request);

        assertEquals(RESERVATION_ID, response.reservationId());
        assertEquals(request.orderId(), response.orderId());
        assertEquals(0, AMOUNT.compareTo(response.amount()));
        assertEquals("CONFIRMED", response.reservationStatus());
        assertEquals(approvedAt, response.approvedAt().toLocalDateTime());
        verify(reservations, never()).confirmReservation(RESERVATION_ID, USER_ID, List.of(3L));
        verifyNoInteractions(toss);
    }

    private void assertError(PaymentErrorCode expected, Runnable action) {
        BusinessException error = assertThrows(BusinessException.class, action::run);
        assertEquals(expected, error.getErrorCode());
    }
}
