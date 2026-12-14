package com.preen.preen_backend.reservation.service;

import com.preen.preen_backend.inventory.service.InventoryService;
import com.preen.preen_backend.reservation.entity.Reservation;
import com.preen.preen_backend.reservation.entity.Reservation.Status;
import com.preen.preen_backend.reservation.entity.ReservationStatusHistory;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import com.preen.preen_backend.reservation.repository.ReservationStatusHistoryRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** 결제 제한 시간(holdExpiresAt)이 지난 PENDING 예약을 취소하고 선점한 재고를 해제한다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationExpiryCommandService {

    /** 날짜·시각은 서버 시간대와 상관없이 한국 시간으로 계산한다. */
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final ReservationRepository reservationRepository;
    private final ReservationStatusHistoryRepository historyRepository;
    private final InventoryService inventoryService;
    private final TransactionTemplate transactionTemplate;
    /** 결과를 모르는 결제(APPROVING)가 있는지 확인한다. */
    private final PaymentRefunder paymentRefunder;

    /**
     * 결제 제한 시간이 지난 PENDING 예약을 취소한다.
     * 예약마다 별도 트랜잭션으로 처리해, 한 건이 실패해도 나머지는 계속 처리한다.
     *
     * @return 만료 처리한 예약 수
     */
    public int expireOverdue() {
        LocalDateTime now = LocalDateTime.now(KST);
        int expired = 0;
        for (Long id : reservationRepository.findIdsByStatusAndHoldExpired(Status.PENDING, now)) {
            try {
                if (Boolean.TRUE.equals(transactionTemplate.execute(tx -> expire(id, now)))) {
                    expired++;
                }
            } catch (RuntimeException e) {
                log.error("예약 만료 처리 실패 reservationId={}", id, e);
            }
        }
        return expired;
    }

    /** 행을 잠근 뒤 다시 확인한다. 그 사이 결제·취소로 상태가 바뀌었으면 건드리지 않는다. */
    private boolean expire(Long reservationId, LocalDateTime now) {
        Reservation reservation = reservationRepository.findByIdForUpdate(reservationId).orElse(null);
        if (reservation == null || !reservation.isStatus(Status.PENDING)
                || reservation.getHoldExpiresAt().isAfter(now)) {
            return false;
        }
        // 결과를 모르는 결제가 있으면 대사 스케줄러가 정리할 때까지 만료하지 않는다.
        if (paymentRefunder.isApprovalInProgress(reservationId)) {
            return false;
        }
        reservation.cancel(now);
        inventoryService.release(reservationId);
        historyRepository.save(ReservationStatusHistory.of(reservationId, null, Status.PENDING, Status.CANCELLED,
                "결제 시간 만료", now));
        return true;
    }
}
