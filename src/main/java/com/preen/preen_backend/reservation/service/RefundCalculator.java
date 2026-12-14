package com.preen.preen_backend.reservation.service;

import com.preen.preen_backend.accommodation.dto.RefundDtos.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/** 환불정책 규칙으로 환불액과 위약금을 계산한다. */
public final class RefundCalculator {

    private RefundCalculator() {
    }

    /**
     * 체크인까지 남은 일수가 daysBefore 이상인 규칙 중 daysBefore가 가장 큰 규칙의 비율을 쓴다.
     * 예: 규칙 7일(100%)·3일(50%)·1일(0%), 5일 남음 → 3일 규칙 → 50%. 맞는 규칙이 없으면 환불 없음.
     * 환불액은 원 단위 아래를 버린다.
     */
    public static RefundAmount calculate(List<RefundRule> rules, BigDecimal paidAmount,
                                         LocalDate today, LocalDate checkIn) {
        long daysLeft = ChronoUnit.DAYS.between(today, checkIn);
        BigDecimal rate = rules.stream()
                .filter(rule -> daysLeft >= rule.daysBefore())
                .max(Comparator.comparing(RefundRule::daysBefore))
                .map(RefundRule::refundRate)
                .orElse(BigDecimal.ZERO);
        BigDecimal refund = paidAmount.multiply(rate).setScale(0, RoundingMode.DOWN);
        return new RefundAmount(refund, paidAmount.subtract(refund));
    }

    /** 환불액과 위약금 (위약금 = 결제 금액 - 환불액) */
    public record RefundAmount(BigDecimal refundAmount, BigDecimal penaltyAmount) {
    }
}
