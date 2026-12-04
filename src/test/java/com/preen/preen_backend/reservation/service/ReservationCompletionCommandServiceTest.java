package com.preen.preen_backend.reservation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.reservation.domain.Reservation;
import com.preen.preen_backend.reservation.domain.Reservation.Status;
import com.preen.preen_backend.reservation.domain.ReservationStatusHistory;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import com.preen.preen_backend.reservation.repository.ReservationStatusHistoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** 체크아웃 시각이 지난 예약의 이용 완료 처리(ReservationCompletionCommandService) 단위 테스트 */
class ReservationCompletionCommandServiceTest {

    // 한국 시간 2026-12-04 11:30
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-04T02:30:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

    private final ReservationRepository reservationRepository = mock(ReservationRepository.class);
    private final ReservationStatusHistoryRepository historyRepository =
            mock(ReservationStatusHistoryRepository.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final ReservationCompletionCommandService service = new ReservationCompletionCommandService(
            reservationRepository, historyRepository, transactionTemplate, CLOCK);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runCallbackInsteadOfTransaction() {
        when(transactionTemplate.execute(any())).thenAnswer(invocation ->
                invocation.<TransactionCallback<Boolean>>getArgument(0).doInTransaction(null));
    }

    private static Reservation reservation(Status status) {
        Reservation reservation = Reservation.pending("R261201-TEST", 1L, 10L, 1L,
                TODAY.minusDays(2), TODAY, 2, "홍길동", null, "{}",
                LocalDateTime.of(2026, 12, 1, 9, 0), LocalDateTime.of(2026, 12, 1, 9, 10));
        if (status == Status.CONFIRMED) {
            reservation.confirm();
        } else if (status == Status.CANCELLED) {
            reservation.cancel(LocalDateTime.of(2026, 12, 1, 9, 5));
        }
        return reservation;
    }

    @Test
    @DisplayName("한국 날짜·시각으로 대상을 찾고, 결제 완료 예약을 이용 완료로 바꾼 뒤 상태 이력을 남긴다")
    void completeConfirmedReservation() {
        Reservation confirmed = reservation(Status.CONFIRMED);
        when(reservationRepository.findIdsByStatusAndCheckOutTimePassed(
                Status.CONFIRMED, TODAY, LocalTime.of(11, 30))).thenReturn(List.of(100L));
        when(reservationRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(confirmed));

        int completed = service.completeCheckedOut();

        assertEquals(1, completed);
        assertEquals(Status.COMPLETED, confirmed.getStatus());
        ArgumentCaptor<ReservationStatusHistory> history = ArgumentCaptor.forClass(ReservationStatusHistory.class);
        verify(historyRepository).save(history.capture());
        assertEquals(Status.CONFIRMED, history.getValue().getPreviousStatus());
        assertEquals(Status.COMPLETED, history.getValue().getNewStatus());
    }

    @Test
    @DisplayName("조회 뒤 잠그는 사이에 취소된 예약은 건드리지 않는다")
    void skipReservationCancelledInBetween() {
        Reservation cancelled = reservation(Status.CANCELLED);
        when(reservationRepository.findIdsByStatusAndCheckOutTimePassed(any(), any(), any()))
                .thenReturn(List.of(100L));
        when(reservationRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(cancelled));

        int completed = service.completeCheckedOut();

        assertEquals(0, completed);
        assertEquals(Status.CANCELLED, cancelled.getStatus());
        verify(historyRepository, never()).save(any());
    }

    @Test
    @DisplayName("한 건이 실패해도 나머지 예약은 계속 처리한다")
    void continueAfterFailure() {
        Reservation confirmed = reservation(Status.CONFIRMED);
        when(reservationRepository.findIdsByStatusAndCheckOutTimePassed(any(), any(), any()))
                .thenReturn(List.of(100L, 101L));
        when(reservationRepository.findByIdForUpdate(100L)).thenThrow(new IllegalStateException("lock timeout"));
        when(reservationRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(confirmed));

        int completed = service.completeCheckedOut();

        assertEquals(1, completed);
        assertEquals(Status.COMPLETED, confirmed.getStatus());
    }
}
