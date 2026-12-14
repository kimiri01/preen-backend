package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.repository.PaymentRepository;
import com.preen.preen_backend.reservation.service.PaidAtProvider;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** payments 테이블에서 예약의 가장 최근 결제 완료 시각을 찾아 예약 응답에 넘긴다. */
@Service
@RequiredArgsConstructor
public class PaymentPaidAtProvider implements PaidAtProvider {
    private final PaymentRepository payments;

    @Override
    public Optional<LocalDateTime> findLatestPaidAt(long reservationId) {
        return payments.findFirstByReservationIdAndPaidAtIsNotNullOrderByPaidAtDesc(reservationId)
                .map(Payment::getPaidAt);
    }
}
