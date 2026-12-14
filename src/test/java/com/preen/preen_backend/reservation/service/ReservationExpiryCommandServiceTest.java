package com.preen.preen_backend.reservation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.inventory.service.InventoryService;
import com.preen.preen_backend.reservation.entity.Reservation;
import com.preen.preen_backend.reservation.entity.Reservation.Status;
import com.preen.preen_backend.reservation.entity.ReservationStatusHistory;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import com.preen.preen_backend.reservation.repository.ReservationStatusHistoryRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** 결제 시간이 지난 예약의 만료 처리(ReservationExpiryCommandService) 단위 테스트 */
class ReservationExpiryCommandServiceTest {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final ReservationRepository reservationRepository = mock(ReservationRepository.class);
    private final ReservationStatusHistoryRepository historyRepository =
            mock(ReservationStatusHistoryRepository.class);
    private final InventoryService inventoryService = mock(InventoryService.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final PaymentRefunder paymentRefunder = mock(PaymentRefunder.class);
    private final ReservationExpiryCommandService service = new ReservationExpiryCommandService(
            reservationRepository, historyRepository, inventoryService, transactionTemplate, paymentRefunder);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runCallbackInsteadOfTransaction() {
        when(transactionTemplate.execute(any())).thenAnswer(invocation ->
                invocation.<TransactionCallback<Boolean>>getArgument(0).doInTransaction(null));
    }

    @Test
    @DisplayName("결제 시간이 지난 PENDING 예약을 취소하고 재고를 해제한다")
    void expiresOverduePendingReservation() {
        Reservation reservation = pendingReservation(LocalDateTime.now(KST).minusMinutes(1));
        when(reservationRepository.findIdsByStatusAndHoldExpired(eq(Status.PENDING), any()))
                .thenReturn(List.of(1L));
        when(reservationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reservation));

        int expired = service.expireOverdue();

        assertEquals(1, expired);
        assertEquals(Status.CANCELLED, reservation.getStatus());
        verify(inventoryService).release(1L);
        ArgumentCaptor<ReservationStatusHistory> history = ArgumentCaptor.forClass(ReservationStatusHistory.class);
        verify(historyRepository).save(history.capture());
        assertEquals("결제 시간 만료", history.getValue().getReason());
    }

    @Test
    @DisplayName("잠근 뒤 다시 보니 이미 결제된 예약이면 건드리지 않는다")
    void skipsReservationPaidInTheMeantime() {
        Reservation reservation = pendingReservation(LocalDateTime.now(KST).minusMinutes(1));
        reservation.confirm();
        when(reservationRepository.findIdsByStatusAndHoldExpired(eq(Status.PENDING), any()))
                .thenReturn(List.of(1L));
        when(reservationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reservation));

        int expired = service.expireOverdue();

        assertEquals(0, expired);
        assertEquals(Status.CONFIRMED, reservation.getStatus());
        verify(inventoryService, never()).release(any());
        verify(historyRepository, never()).save(any());
    }

    @Test
    @DisplayName("결과를 모르는 결제(APPROVING)가 있으면 만료를 미룬다")
    void waitsWhileApprovalInProgress() {
        Reservation reservation = pendingReservation(LocalDateTime.now(KST).minusMinutes(1));
        when(reservationRepository.findIdsByStatusAndHoldExpired(eq(Status.PENDING), any()))
                .thenReturn(List.of(1L));
        when(reservationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reservation));
        when(paymentRefunder.isApprovalInProgress(1L)).thenReturn(true);

        int expired = service.expireOverdue();

        assertEquals(0, expired);
        assertEquals(Status.PENDING, reservation.getStatus());
        verify(inventoryService, never()).release(any());
        verify(historyRepository, never()).save(any());
    }

    private static Reservation pendingReservation(LocalDateTime holdExpiresAt) {
        LocalDate checkIn = LocalDate.now(KST).plusDays(10);
        return Reservation.pending("R261201-TEST", 7L, 10L, 1L, checkIn, checkIn.plusDays(2), 2, "홍길동", null, "{}",
                holdExpiresAt.minusMinutes(10), holdExpiresAt);
    }
}
