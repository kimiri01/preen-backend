
package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.exception.PaymentErrorCode;
import com.preen.preen_backend.payment.repository.PaymentRepository;
import com.preen.preen_backend.reservation.domain.Reservation;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 결제 준비 서비스의 예약 검증 및 결제 생성 기능을 검증한다.
 */
@ExtendWith(MockitoExtension.class)
class PaymentPrepareCommandServiceTest {

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private Reservation reservation;

    @Mock
    private Payment payment;

    @InjectMocks
    private PaymentPrepareCommandService service;

    private final Long reservationId = 1L;
    private final Long userId = 10L;
    private final BigDecimal amount = new BigDecimal("50000");

    // 결제 가능한 본인 예약을 설정한다.
    private void mockValidReservation() {
        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.of(reservation));

        when(reservation.getUserId()).thenReturn(userId);

        when(reservation.isStatus(Reservation.Status.PENDING))
                .thenReturn(true);

        when(reservation.getHoldExpiresAt())
                .thenReturn(LocalDateTime.now().plusMinutes(10));

        when(reservation.getTotalPrice()).thenReturn(amount);
    }

    @Test
    void 다른_사용자의_예약은_결제할_수_없다() {
        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.of(reservation));

        when(reservation.getUserId()).thenReturn(20L);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.prepare(reservationId, userId)
        );

        assertEquals(
                PaymentErrorCode.RESERVATION_NOT_FOUND,
                exception.getErrorCode()
        );

        verifyNoInteractions(paymentRepository);
    }

    @Test
    void 만료된_예약은_결제할_수_없다() {
        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.of(reservation));

        when(reservation.getUserId()).thenReturn(userId);

        when(reservation.isStatus(Reservation.Status.PENDING))
                .thenReturn(true);

        when(reservation.getHoldExpiresAt())
                .thenReturn(LocalDateTime.now().minusMinutes(1));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.prepare(reservationId, userId)
        );

        assertEquals(
                PaymentErrorCode.RESERVATION_HOLD_EXPIRED,
                exception.getErrorCode()
        );

        verifyNoInteractions(paymentRepository);
    }

    @Test
    void 기존_READY_결제는_재사용한다() {
        mockValidReservation();

        when(paymentRepository
                .findFirstByReservationIdAndStatusOrderByIdDesc(
                        reservationId,
                        Payment.PaymentStatus.READY
                ))
                .thenReturn(Optional.of(payment));

        when(payment.getAmount()).thenReturn(amount);

        Payment result = service.prepare(reservationId, userId);

        assertSame(payment, result);

        verify(paymentRepository, never()).save(any());
    }

    @Test
    void 잘못된_예약_ID는_거부한다() {
        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.prepare(-1L, userId)
        );

        assertEquals(
                PaymentErrorCode.INVALID_PAYMENT_REQUEST,
                exception.getErrorCode()
        );

        verifyNoInteractions(
                reservationRepository,
                paymentRepository
        );
    }

    @Test
    void 존재하지_않는_예약은_거부한다() {
        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.empty());

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.prepare(reservationId, userId)
        );

        assertEquals(
                PaymentErrorCode.RESERVATION_NOT_FOUND,
                exception.getErrorCode()
        );

        verifyNoInteractions(paymentRepository);
    }

    @Test
    void 정상_예약이면_새로운_결제를_생성한다() {
        mockValidReservation();

        when(paymentRepository
                .findFirstByReservationIdAndStatusOrderByIdDesc(
                        reservationId,
                        Payment.PaymentStatus.READY
                ))
                .thenReturn(Optional.empty());

        when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Payment result = service.prepare(reservationId, userId);

        assertEquals(reservationId, result.getReservationId());
        assertEquals(0, amount.compareTo(result.getAmount()));
        assertEquals(Payment.PaymentStatus.READY, result.getStatus());
        assertNotNull(result.getOrderId());

        verify(reservationRepository)
                .findByIdForUpdate(reservationId);

        verify(paymentRepository).save(any(Payment.class));
    }

    @Test
    void 결제할_수_없는_예약_상태는_거부한다() {
        when(reservationRepository.findByIdForUpdate(reservationId))
                .thenReturn(Optional.of(reservation));

        when(reservation.getUserId()).thenReturn(userId);

        when(reservation.isStatus(Reservation.Status.PENDING))
                .thenReturn(false);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.prepare(reservationId, userId)
        );

        assertEquals(
                PaymentErrorCode.RESERVATION_NOT_PENDING,
                exception.getErrorCode()
        );

        verifyNoInteractions(paymentRepository);
    }

    @Test
    void 잘못된_결제_금액은_거부한다() {
        mockValidReservation();

        when(reservation.getTotalPrice())
                .thenReturn(BigDecimal.ZERO);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.prepare(reservationId, userId)
        );

        assertEquals(
                PaymentErrorCode.INVALID_PAYMENT_AMOUNT,
                exception.getErrorCode()
        );

        verifyNoInteractions(paymentRepository);
    }

    @Test
    void 기존_결제_금액이_예약_금액과_다르면_거부한다() {
        mockValidReservation();

        when(paymentRepository
                .findFirstByReservationIdAndStatusOrderByIdDesc(
                        reservationId,
                        Payment.PaymentStatus.READY
                ))
                .thenReturn(Optional.of(payment));

        when(payment.getAmount())
                .thenReturn(new BigDecimal("30000"));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.prepare(reservationId, userId)
        );

        assertEquals(
                PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH,
                exception.getErrorCode()
        );

        verify(paymentRepository, never()).save(any());
    }
}
