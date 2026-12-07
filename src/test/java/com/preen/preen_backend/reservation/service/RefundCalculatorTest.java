package com.preen.preen_backend.reservation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.preen.preen_backend.accommodation.dto.RefundDtos.RefundRule;
import com.preen.preen_backend.reservation.service.RefundCalculator.RefundAmount;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 환불정책 규칙으로 환불액·위약금을 계산하는 RefundCalculator 단위 테스트. */
class RefundCalculatorTest {

    private static final LocalDate CHECK_IN = LocalDate.of(2026, 12, 20);
    private static final BigDecimal PAID = new BigDecimal("240000");

    // 7일 전까지 100%, 3일 전까지 50%, 그 뒤로는 환불 없음
    private static final List<RefundRule> RULES = List.of(
            new RefundRule(7, new BigDecimal("1.00")),
            new RefundRule(3, new BigDecimal("0.50")),
            new RefundRule(0, new BigDecimal("0.00")));

    @Test
    @DisplayName("남은 일수 이하인 규칙 중 daysBefore가 가장 큰 규칙을 쓴다")
    void usesClosestMatchingRule() {
        RefundAmount fiveDaysLeft = RefundCalculator.calculate(RULES, PAID, CHECK_IN.minusDays(5), CHECK_IN);
        assertAmount("120000", "120000", fiveDaysLeft);

        RefundAmount tenDaysLeft = RefundCalculator.calculate(RULES, PAID, CHECK_IN.minusDays(10), CHECK_IN);
        assertAmount("240000", "0", tenDaysLeft);

        RefundAmount sevenDaysLeft = RefundCalculator.calculate(RULES, PAID, CHECK_IN.minusDays(7), CHECK_IN);
        assertAmount("240000", "0", sevenDaysLeft);

        RefundAmount oneDayLeft = RefundCalculator.calculate(RULES, PAID, CHECK_IN.minusDays(1), CHECK_IN);
        assertAmount("0", "240000", oneDayLeft);
    }

    @Test
    @DisplayName("맞는 규칙이 없으면 환불 없이 전액 위약금이다")
    void noMatchingRuleMeansNoRefund() {
        List<RefundRule> onlyEarlyRule = List.of(new RefundRule(7, new BigDecimal("1.00")));

        RefundAmount amount = RefundCalculator.calculate(onlyEarlyRule, PAID, CHECK_IN.minusDays(2), CHECK_IN);
        assertAmount("0", "240000", amount);

        RefundAmount noRules = RefundCalculator.calculate(List.of(), PAID, CHECK_IN.minusDays(30), CHECK_IN);
        assertAmount("0", "240000", noRules);
    }

    @Test
    @DisplayName("환불액은 원 단위 아래를 버리고, 위약금은 결제 금액에서 환불액을 뺀 값이다")
    void roundsRefundDown() {
        List<RefundRule> rules = List.of(new RefundRule(0, new BigDecimal("0.33")));

        RefundAmount amount = RefundCalculator.calculate(rules, new BigDecimal("100001.00"),
                CHECK_IN.minusDays(1), CHECK_IN);

        assertAmount("33000", "67001", amount);
    }

    private static void assertAmount(String refund, String penalty, RefundAmount actual) {
        assertEquals(0, new BigDecimal(refund).compareTo(actual.refundAmount()), "환불액");
        assertEquals(0, new BigDecimal(penalty).compareTo(actual.penaltyAmount()), "위약금");
    }
}
