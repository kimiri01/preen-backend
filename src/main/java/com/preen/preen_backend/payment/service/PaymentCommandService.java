package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.client.TossPaymentClient;
import com.preen.preen_backend.payment.client.TossPaymentClient.Approval;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmRequest;
import com.preen.preen_backend.payment.dto.PaymentDtos.PrepareResponse;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmResponse;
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
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentCommandService {
    /** 날짜·시각은 서버 시간대와 상관없이 한국 시간으로 계산한다. */
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final PaymentReservationRepository reservations;
    private final PaymentRepository payments;
    private final TossPaymentClient tossPaymentClient;
    private final PaymentLogCommandService paymentLogs;

    @Transactional
    public PrepareResponse preparePayment(long userId, long reservationId) {
        PaymentReservation reservation = reservations.findOwnedReservationForUpdate(reservationId, userId)
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_NOT_FOUND));
        validateReservationPayable(reservation);

        BigDecimal amount = reservation.totalPrice().stripTrailingZeros();
        boolean invalidAmount = amount.signum() <= 0 || amount.scale() > 0;
        if (invalidAmount) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_INVALID_AMOUNT);
        }

        Payment payment = payments.findFirstByReservationIdAndStatusOrderByIdDesc(reservationId, Status.READY)
                .orElseGet(() -> payments.save(Payment.prepareTossPayment(
                        reservationId, "preen-" + UUID.randomUUID(), amount)));
        if (payment.getPaymentKey() != null) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
        }
        if (payment.getAmount().compareTo(amount) != 0) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_INVALID_AMOUNT);
        }
        return new PrepareResponse(payment.getOrderId(), payment.getAmount(), "PREEN 예약 " + reservation.reservationNo());
    }

    @Transactional(noRollbackFor = ApprovalOutcomeException.class)
    public ConfirmResponse confirmPayment(long userId, ConfirmRequest request) {
        long reservationId = payments.findReservationIdByOrderId(request.orderId())
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND));
        PaymentReservation reservation = reservations.findOwnedReservationForUpdate(reservationId, userId)
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND));

        // 만료 처리와 같은 예약 행을 먼저 잠그고, 잠금 이후의 결제 상태를 읽는다.
        Payment payment = payments.findByOrderIdForUpdate(request.orderId())
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND));
        boolean amountMismatch = payment.getAmount().compareTo(request.amount()) != 0
                || reservation.totalPrice().compareTo(payment.getAmount()) != 0;
        if (amountMismatch) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_INVALID_AMOUNT);
        }
        if (payment.getStatus() == Status.PAID) {
            if (!request.paymentKey().equals(payment.getPaymentKey())) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_CONFIRM_MISMATCH);
            }
            if (!"CONFIRMED".equals(reservation.status())) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_READY);
            }
            return confirmedResponse(payment);
        }

        validateReservationPayable(reservation);
        boolean readyTossPayment = payment.getStatus() == Status.READY
                && "TOSS_PAYMENTS".equals(payment.getPgProvider());
        if (!readyTossPayment) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_READY);
        }
        List<Long> inventoryIds = reservations.findHeldInventoryIds(reservationId);
        boolean holdCoversStay = reservation.nights() > 0 && inventoryIds.size() == reservation.nights();
        if (!holdCoversStay) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_HOLD_UNAVAILABLE);
        }

        Approval approval = resolveApproval(payment, request);
        payment.markPaid(approval.paymentKey(),
                approval.approvedAt().atZoneSameInstant(KST).toLocalDateTime());
        reservations.confirmReservation(reservationId, userId, inventoryIds);
        return confirmedResponse(payment);
    }

    private Approval resolveApproval(Payment payment, ConfirmRequest request) {
        String attemptedKey = payment.getPaymentKey();
        if (attemptedKey != null && !attemptedKey.equals(request.paymentKey())) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
        }

        try {
            Approval approval = attemptedKey == null
                    ? tossPaymentClient.confirm(request)
                    : tossPaymentClient.lookupCompletedPayment(request);
            paymentLogs.record(payment.getId(), EventType.CONFIRM_DONE, null);
            return approval;
        } catch (BusinessException error) {
            if (error.getErrorCode() == PaymentErrorCode.PAYMENT_TOSS_REJECTED) {
                payment.markFailed();
                paymentLogs.record(payment.getId(), EventType.CONFIRM_REJECTED, error.getErrorCode().name());
                throw new ApprovalOutcomeException(PaymentErrorCode.PAYMENT_TOSS_REJECTED);
            }
            if (error.getErrorCode() == PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE) {
                payment.rememberApprovalAttempt(request.paymentKey());
                paymentLogs.record(payment.getId(), EventType.CONFIRM_UNKNOWN, error.getErrorCode().name());
                throw new ApprovalOutcomeException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
            }
            throw error;
        }
    }

    // 토스 결과를 확인한 뒤 실패·보류 기록만 커밋합니다.
    private static final class ApprovalOutcomeException extends BusinessException {
        private ApprovalOutcomeException(PaymentErrorCode errorCode) {
            super(errorCode);
        }
    }

    private ConfirmResponse confirmedResponse(Payment payment) {
        OffsetDateTime approvedAt = payment.getPaidAt().atZone(KST).toOffsetDateTime();
        return new ConfirmResponse(payment.getReservationId(), payment.getOrderId(),
                payment.getAmount(), "CONFIRMED", approvedAt);
    }

    private void validateReservationPayable(PaymentReservation reservation) {
        if (!reservation.holdExpiresAt().isAfter(LocalDateTime.now(KST))) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_EXPIRED);
        }
        if (!"PENDING".equals(reservation.status())) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_NOT_PENDING);
        }
    }
}
