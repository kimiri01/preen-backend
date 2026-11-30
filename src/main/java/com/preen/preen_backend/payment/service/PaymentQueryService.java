package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.repository.PaymentRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PaymentQueryService {
    private final PaymentRepository payments;

    // 예약에 기록된 가장 최근 결제 완료 시각을 조회합니다.
    public Optional<LocalDateTime> findLatestPaidAt(long reservationId) {
        return payments.findFirstByReservationIdAndPaidAtIsNotNullOrderByPaidAtDesc(reservationId)
                .map(Payment::getPaidAt);
    }
}
