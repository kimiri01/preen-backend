package com.preen.preen_backend.reservation.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 숙소 체크아웃 시각이 지난 결제 완료 예약을 주기적으로 이용 완료로 바꾼다.
 * 주기는 application.properties의 staybook.reservation.complete-interval-ms (기본 5분)
 * 서버가 여러 대여도 예약 행을 잠그고 상태를 다시 확인하므로 중복 처리되지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationCompletionScheduler {

    private final ReservationCompletionCommandService reservationCompletionCommandService;

    @Scheduled(fixedDelayString = "${staybook.reservation.complete-interval-ms:300000}",
            initialDelayString = "${staybook.reservation.complete-initial-delay-ms:60000}")
    public void completeCheckedOutReservations() {
        int completed = reservationCompletionCommandService.completeCheckedOut();
        if (completed > 0) {
            log.info("체크아웃 시각이 지난 예약 {}건을 이용 완료로 바꿨습니다.", completed);
        }
    }
}
