package com.preen.preen_backend.reservation.service;

import java.math.BigDecimal;

/**
 * 예약 취소 때 결제를 환불하기 위한 연결 지점.
 * 의존 방향이 payment → reservation이므로 인터페이스는 reservation에 두고 payment가 구현한다.
 */
public interface PaymentRefunder {

    /** 예약의 PAID 결제를 refundAmount만큼 취소하고 환불 기록을 남긴다. PAID 결제가 없으면 아무것도 하지 않는다. */
    void refund(Long reservationId, BigDecimal refundAmount, BigDecimal penaltyAmount, String reason);
}
