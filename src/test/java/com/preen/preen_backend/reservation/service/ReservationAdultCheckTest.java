package com.preen.preen_backend.reservation.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 예약 성인 확인(만 19세) 규칙 테스트 */
class ReservationAdultCheckTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

    @Test
    @DisplayName("만 19세가 되는 날부터 예약할 수 있다")
    void exactly19() {
        assertTrue(ReservationCommandService.isAdult(LocalDate.of(2007, 12, 7), TODAY));
    }

    @Test
    @DisplayName("하루라도 모자라면 예약할 수 없다")
    void oneDayShort() {
        assertFalse(ReservationCommandService.isAdult(LocalDate.of(2007, 12, 8), TODAY));
    }

    @Test
    @DisplayName("생년월일이 없으면 예약할 수 없다")
    void noBirthDate() {
        assertFalse(ReservationCommandService.isAdult(null, TODAY));
    }
}
