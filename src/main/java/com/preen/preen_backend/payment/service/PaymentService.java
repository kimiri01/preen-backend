package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.dto.PaymentDtos.PrepareResponse;
import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.entity.Payment.Status;
import com.preen.preen_backend.payment.exception.PaymentErrorCode;
import com.preen.preen_backend.payment.repository.PaymentRepository;
import com.preen.preen_backend.payment.repository.PaymentReservationRepository;
import com.preen.preen_backend.payment.repository.PaymentReservationRepository.PaymentReservation;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentService {
    private final PaymentReservationRepository reservations;
    private final PaymentRepository payments;

    @Transactional
    public PrepareResponse preparePayment(long userId, long reservationId) {
        PaymentReservation reservation = reservations.findOwnedReservationForUpdate(reservationId, userId)
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_NOT_FOUND));
        if (!reservation.holdExpiresAt().isAfter(LocalDateTime.now())) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_EXPIRED);
        }
        if (!"PENDING".equals(reservation.status())) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_NOT_PENDING);
        }

        BigDecimal amount = reservation.totalPrice().stripTrailingZeros();
        if (amount.signum() <= 0 || amount.scale() > 0) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_INVALID_AMOUNT);
        }

        Payment payment = payments.findFirstByReservationIdAndStatusOrderByIdDesc(reservationId, Status.READY)
                .orElseGet(() -> payments.save(Payment.prepareTossPayment(
                        reservationId, "preen-" + UUID.randomUUID(), amount)));
        if (payment.getAmount().compareTo(amount) != 0) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_INVALID_AMOUNT);
        }
        return new PrepareResponse(payment.getOrderId(), payment.getAmount(), "PREEN 예약 " + reservation.reservationNo());
    }
}
