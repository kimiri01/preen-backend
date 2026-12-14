package com.preen.preen_backend.reservation.service;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 예약 응답에 결제 승인 시각을 싣기 위한 연결 지점.
 * 의존 방향이 payment → reservation이므로 인터페이스는 reservation에 두고 payment가 구현한다.
 */
public interface PaidAtProvider {

    /** 예약의 가장 최근 결제 완료 시각. 결제 완료 기록이 없으면 비어 있다. */
    Optional<LocalDateTime> findLatestPaidAt(long reservationId);
}
