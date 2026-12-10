package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.payment.repository.RefundRepository;
import com.preen.preen_backend.payment.repository.RefundRepository.RefundRow;
import com.preen.preen_backend.reservation.dto.ReservationDtos;
import com.preen.preen_backend.reservation.dto.ReservationDtos.RefundInfo;
import com.preen.preen_backend.reservation.service.RefundInfoProvider;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** refunds 테이블에서 예약별 최신 환불 내역을 찾아 예약 응답에 넘긴다. */
@Service
@RequiredArgsConstructor
public class PaymentRefundInfoProvider implements RefundInfoProvider {
    private final RefundRepository refunds;

    @Override
    public Map<Long, RefundInfo> findByReservationIds(Collection<Long> reservationIds) {
        if (reservationIds.isEmpty()) {
            return Map.of();
        }
        return refunds.findRowsByReservationIds(reservationIds).stream()
                .collect(Collectors.toMap(RefundRow::getReservationId,
                        row -> new RefundInfo(row.getAmount(), row.getPenaltyAmount(),
                                row.getStatus().name(), ReservationDtos.toKst(row.getRefundedAt())),
                        (latest, older) -> latest));
    }
}
