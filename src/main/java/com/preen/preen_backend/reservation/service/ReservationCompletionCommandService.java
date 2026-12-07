package com.preen.preen_backend.reservation.service;

import com.preen.preen_backend.reservation.entity.Reservation;
import com.preen.preen_backend.reservation.entity.Reservation.Status;
import com.preen.preen_backend.reservation.entity.ReservationStatusHistory;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import com.preen.preen_backend.reservation.repository.ReservationStatusHistoryRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 숙소 체크아웃 시각(한국 시간)이 지난 결제 완료(CONFIRMED) 예약을 이용 완료(COMPLETED)로 바꾼다.
 * 취소된 예약과 결제 대기 예약은 대상이 아니다. 재고(booked_count)는 그대로 둔다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationCompletionCommandService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    static final String COMPLETION_REASON = "체크아웃 시각 경과";

    private final ReservationRepository reservationRepository;
    private final ReservationStatusHistoryRepository historyRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    /**
     * 체크아웃 시각이 지난 예약을 이용 완료로 바꾼다.
     * 예약마다 별도 트랜잭션으로 처리해, 한 건이 실패해도 나머지는 계속 처리한다.
     *
     * @return 이용 완료로 바꾼 예약 수
     */
    public int completeCheckedOut() {
        LocalDateTime now = LocalDateTime.now(clock.withZone(KST));
        int completed = 0;
        for (Long id : reservationRepository.findIdsByStatusAndCheckOutTimePassed(
                Status.CONFIRMED, now.toLocalDate(), now.toLocalTime())) {
            try {
                if (Boolean.TRUE.equals(transactionTemplate.execute(tx -> complete(id, now)))) {
                    completed++;
                }
            } catch (RuntimeException e) {
                log.error("예약 이용 완료 처리 실패 reservationId={}", id, e);
            }
        }
        return completed;
    }

    /** 행을 잠근 뒤 다시 확인한다. 그 사이 취소 등으로 상태가 바뀌었으면 건드리지 않는다. */
    private boolean complete(Long reservationId, LocalDateTime now) {
        Reservation reservation = reservationRepository.findByIdForUpdate(reservationId).orElse(null);
        boolean isStillConfirmed = reservation != null && reservation.isStatus(Status.CONFIRMED);
        if (!isStillConfirmed) {
            return false;
        }
        reservation.complete();
        historyRepository.save(ReservationStatusHistory.of(
                reservationId, null, Status.CONFIRMED, Status.COMPLETED, COMPLETION_REASON, now));
        return true;
    }
}
