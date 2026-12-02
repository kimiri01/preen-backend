
package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.exception.PaymentErrorCode;
import com.preen.preen_backend.payment.repository.PaymentRepository;
import com.preen.preen_backend.reservation.domain.Reservation;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 예약 정보를 검증하고 결제 준비 정보를 생성하거나 재사용한다.
 */
@Service
@RequiredArgsConstructor
public class PaymentPrepareCommandService {

    private final ReservationRepository reservationRepository;
    private final PaymentRepository paymentRepository;

    /**
     * 로그인 사용자의 예약에 대한 결제 준비를 처리한다.
     */
    @Transactional
    public Payment prepare(Long reservationId, Long userId) {

        boolean invalidRequest = reservationId == null
                || reservationId <= 0
                || userId == null
                || userId <= 0;

        if (invalidRequest) {
            throw new BusinessException(
                    PaymentErrorCode.INVALID_PAYMENT_REQUEST
            );
        }

        // 예약 행을 잠가 동일 예약의 동시 결제 준비 요청을 제어한다.
        Reservation reservation = reservationRepository
                .findByIdForUpdate(reservationId)
                .orElseThrow(() -> new BusinessException(
                        PaymentErrorCode.RESERVATION_NOT_FOUND
                ));

        // 로그인 사용자의 본인 예약인지 확인한다.
        boolean isOwner = userId.equals(reservation.getUserId());

        if (!isOwner) {
            throw new BusinessException(
                    PaymentErrorCode.RESERVATION_NOT_FOUND
            );
        }

        // 결제 가능한 예약 상태인지 확인한다.
        if (!reservation.isStatus(Reservation.Status.PENDING)) {
            throw new BusinessException(
                    PaymentErrorCode.RESERVATION_NOT_PENDING
            );
        }

        // 예약 대기 시간이 만료되었는지 확인한다.
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime holdExpiresAt = reservation.getHoldExpiresAt();

        boolean isExpired = holdExpiresAt == null
                || !holdExpiresAt.isAfter(now);

        if (isExpired) {
            throw new BusinessException(
                    PaymentErrorCode.RESERVATION_HOLD_EXPIRED
            );
        }

        // 클라이언트가 전달한 금액이 아닌 서버의 예약 금액을 사용한다.
        BigDecimal amount = reservation.getTotalPrice();

        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException(
                    PaymentErrorCode.INVALID_PAYMENT_AMOUNT
            );
        }

        // 기존 READY 상태의 결제 정보가 있으면 재사용한다.
        var existingPayment = paymentRepository
                .findFirstByReservationIdAndStatusOrderByIdDesc(
                        reservationId,
                        Payment.PaymentStatus.READY
                );

        if (existingPayment.isPresent()) {
            Payment payment = existingPayment.get();

            if (payment.getAmount().compareTo(amount) != 0) {
                throw new BusinessException(
                        PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH
                );
            }

            return payment;
        }

        // 신규 결제 준비 정보를 생성한다.
        Payment payment = Payment.prepare(
                reservationId,
                UUID.randomUUID().toString(),
                "UNASSIGNED",
                amount
        );

        return paymentRepository.save(payment);
    }
}
