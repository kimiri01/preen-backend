package com.preen.preen_backend.reservation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.accommodation.service.AccommodationOwnerQueryService;
import com.preen.preen_backend.accommodation.service.RefundPolicyQueryService;
import com.preen.preen_backend.accommodation.service.RoomQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.inventory.service.InventoryService;
import com.preen.preen_backend.reservation.entity.Reservation;
import com.preen.preen_backend.reservation.entity.Reservation.Status;
import com.preen.preen_backend.reservation.entity.ReservationStatusHistory;
import com.preen.preen_backend.reservation.dto.ReservationDtos.CancelRequest;
import com.preen.preen_backend.reservation.dto.ReservationDtos.ReservationResponse;
import com.preen.preen_backend.reservation.exception.ReservationErrorCode;
import com.preen.preen_backend.reservation.repository.ReservationPriceItemRepository;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import com.preen.preen_backend.reservation.repository.ReservationStatusHistoryRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * 예약 취소(ReservationCommandService.cancel) 단위 테스트.
 * DB·토스 없이 Repository·재고·환불을 가짜(mock)로 바꿔서 취소 흐름과 환불 금액 계산을 검사합니다.
 */
class ReservationCancelTest {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final Long USER_ID = 7L;
    private static final Long RESERVATION_ID = 100L;
    // 7일 전까지 100%, 3일 전까지 50%, 그 뒤로는 환불 없음
    private static final String POLICY_SNAPSHOT = """
            {"id":1,"version":"v1","policyText":"환불 규정","rules":[
              {"daysBefore":7,"refundRate":1.00},
              {"daysBefore":3,"refundRate":0.50},
              {"daysBefore":0,"refundRate":0.00}]}""";

    @Mock private ReservationRepository reservationRepository;
    @Mock private ReservationPriceItemRepository priceItemRepository;
    @Mock private ReservationStatusHistoryRepository historyRepository;
    @Mock private RoomQueryService roomQueryService;
    @Mock private AccommodationOwnerQueryService accommodationOwnerQueryService;
    @Mock private RefundPolicyQueryService refundPolicyQueryService;
    @Mock private InventoryService inventoryService;
    @Mock private RefundInfoProvider refundInfoProvider;
    @Mock private PaymentRefunder paymentRefunder;
    @Mock private PaidAtProvider paidAtProvider;

    @Mock private TransactionTemplate transactionTemplate;

    private ReservationCommandService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        ObjectMapper objectMapper = JsonMapper.builder().build();
        // 취소 응답은 상세 조회와 같은 변환을 쓰므로 진짜 ReservationQueryService에 가짜 의존성을 넣는다.
        ReservationQueryService queryService = new ReservationQueryService(reservationRepository,
                priceItemRepository, roomQueryService, refundInfoProvider, paidAtProvider, objectMapper);
        // 취소에 쓰지 않는 회원 조회·예약 설정 자리에는 null을 넣는다.
        service = new ReservationCommandService(reservationRepository, priceItemRepository, historyRepository,
                null, roomQueryService, accommodationOwnerQueryService, refundPolicyQueryService, inventoryService,
                paymentRefunder, queryService, null, objectMapper);
        when(roomQueryService.getRoomInfo(1L)).thenReturn(new RoomInfo(1L, 10L, "제주 스테이", "오션뷰",
                2, 4, new BigDecimal("20000"), new BigDecimal("120000"), true));
    }

    @Test
    @DisplayName("결제된 예약을 5일 전에 취소하면 재고를 되돌리고 50%를 환불한다")
    void cancelConfirmedReservationRefundsByPolicy() {
        Reservation reservation = reservation(LocalDate.now(KST).plusDays(5));
        reservation.confirm();
        when(reservationRepository.findByIdForUpdate(RESERVATION_ID)).thenReturn(Optional.of(reservation));

        ReservationResponse response = service.cancel(USER_ID, RESERVATION_ID, new CancelRequest(" 일정 변경 "));

        assertEquals("CANCELLED", response.status());
        verify(inventoryService).release(RESERVATION_ID);
        verify(paymentRefunder).refund(RESERVATION_ID, new BigDecimal("120000"), new BigDecimal("120000"),
                "일정 변경");
        ArgumentCaptor<ReservationStatusHistory> history = ArgumentCaptor.forClass(ReservationStatusHistory.class);
        verify(historyRepository).save(history.capture());
        assertEquals("일정 변경", history.getValue().getReason());
    }

    @Test
    @DisplayName("결제 전(PENDING) 예약은 재고만 되돌리고 환불하지 않는다. 본문이 없어도 된다")
    void cancelPendingReservationSkipsRefund() {
        Reservation reservation = reservation(LocalDate.now(KST).plusDays(5));
        when(reservationRepository.findByIdForUpdate(RESERVATION_ID)).thenReturn(Optional.of(reservation));

        ReservationResponse response = service.cancel(USER_ID, RESERVATION_ID, null);

        assertEquals("CANCELLED", response.status());
        verify(inventoryService).release(RESERVATION_ID);
        verify(paymentRefunder, never()).refund(any(), any(), any(), any());
    }

    @Test
    @DisplayName("결과를 모르는 결제(APPROVING)가 있으면 PENDING 예약을 취소하지 않는다")
    void cannotCancelWhileApprovalInProgress() {
        Reservation reservation = reservation(LocalDate.now(KST).plusDays(5));
        when(reservationRepository.findByIdForUpdate(RESERVATION_ID)).thenReturn(Optional.of(reservation));
        when(paymentRefunder.isApprovalInProgress(RESERVATION_ID)).thenReturn(true);

        assertError(ReservationErrorCode.PAYMENT_IN_PROGRESS);
        assertEquals(Status.PENDING, reservation.getStatus());
        verifyNoInteractions(inventoryService);
        verify(historyRepository, never()).save(any());
    }

    @Test
    @DisplayName("결제 시간이 지난 PENDING 예약은 만료해 재고를 되돌린다")
    void expireOverdueReservation() {
        Reservation reservation = expiredReservation();

        assertEquals(1, service.expireOverdue());

        assertEquals(Status.CANCELLED, reservation.getStatus());
        verify(inventoryService).release(RESERVATION_ID);
    }

    @Test
    @DisplayName("결과를 모르는 결제(APPROVING)가 있으면 만료를 미룬다")
    void expireWaitsWhileApprovalInProgress() {
        Reservation reservation = expiredReservation();
        when(paymentRefunder.isApprovalInProgress(RESERVATION_ID)).thenReturn(true);

        assertEquals(0, service.expireOverdue());

        assertEquals(Status.PENDING, reservation.getStatus());
        verifyNoInteractions(inventoryService);
    }

    @Test
    @DisplayName("체크인 당일에는 취소할 수 없다")
    void cannotCancelOnCheckInDay() {
        Reservation reservation = reservation(LocalDate.now(KST));
        reservation.confirm();
        when(reservationRepository.findByIdForUpdate(RESERVATION_ID)).thenReturn(Optional.of(reservation));

        assertError(ReservationErrorCode.NOT_CANCELLABLE);
        assertEquals(Status.CONFIRMED, reservation.getStatus());
        verifyNoInteractions(inventoryService, paymentRefunder);
    }

    @Test
    @DisplayName("이미 취소된 예약은 다시 취소할 수 없다")
    void cannotCancelTwice() {
        Reservation reservation = reservation(LocalDate.now(KST).plusDays(5));
        reservation.cancel(LocalDateTime.now(KST));
        when(reservationRepository.findByIdForUpdate(RESERVATION_ID)).thenReturn(Optional.of(reservation));

        assertError(ReservationErrorCode.NOT_CANCELLABLE);
        verifyNoInteractions(inventoryService, paymentRefunder);
    }

    @Test
    @DisplayName("남의 예약은 없는 예약으로 응답한다")
    void otherUsersReservationIsNotFound() {
        Reservation reservation = reservation(LocalDate.now(KST).plusDays(5));
        when(reservationRepository.findByIdForUpdate(RESERVATION_ID)).thenReturn(Optional.of(reservation));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.cancel(999L, RESERVATION_ID, null));

        assertEquals(ReservationErrorCode.RESERVATION_NOT_FOUND, error.getErrorCode());
        verify(historyRepository, never()).save(any());
        verify(inventoryService, never()).release(eq(RESERVATION_ID));
    }

    @Test
    @DisplayName("환불정책 스냅샷에 규칙이 없으면 0%로 계산하지 않고 환불 전에 실패한다")
    void missingRefundRulesFailsBeforeRefund() {
        Reservation reservation = reservation(LocalDate.now(KST).plusDays(5));
        reservation.confirm();
        ReflectionTestUtils.setField(reservation, "refundPolicySnapshot", "{\"id\":1,\"policyText\":\"규정\"}");
        when(reservationRepository.findByIdForUpdate(RESERVATION_ID)).thenReturn(Optional.of(reservation));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.cancel(USER_ID, RESERVATION_ID, null));

        assertEquals(true, error.getMessage().contains("reservationId=" + RESERVATION_ID));
        verifyNoInteractions(paymentRefunder);
    }

    private void assertError(ReservationErrorCode expected) {
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.cancel(USER_ID, RESERVATION_ID, null));
        assertEquals(expected, error.getErrorCode());
    }

    // 결제 시간이 지난 예약 1건을 만들고, 만료가 쓰는 TransactionTemplate은 콜백을 바로 실행하게 한다.
    @SuppressWarnings("unchecked")
    private Reservation expiredReservation() {
        Reservation reservation = reservation(LocalDate.now(KST).plusDays(5));
        ReflectionTestUtils.setField(reservation, "holdExpiresAt", LocalDateTime.now(KST).minusMinutes(1));
        when(reservationRepository.findIdsByStatusAndHoldExpired(eq(Status.PENDING), any()))
                .thenReturn(List.of(RESERVATION_ID));
        when(reservationRepository.findByIdForUpdate(RESERVATION_ID)).thenReturn(Optional.of(reservation));
        when(transactionTemplate.execute(any())).thenAnswer(call ->
                ((TransactionCallback<Boolean>) call.getArgument(0)).doInTransaction(null));
        return reservation;
    }

    private static Reservation reservation(LocalDate checkIn) {
        LocalDateTime createdAt = LocalDateTime.now(KST).minusDays(1);
        Reservation reservation = Reservation.pending("R0001", USER_ID, 1L, 1L, checkIn, checkIn.plusDays(2), 2,
                "홍길동", "010-0000-0000", POLICY_SNAPSHOT, createdAt, createdAt.plusMinutes(10));
        ReflectionTestUtils.setField(reservation, "id", RESERVATION_ID); // id는 DB가 만들기 때문에 직접 넣어 줍니다
        ReflectionTestUtils.setField(reservation, "totalPrice", new BigDecimal("240000"));
        return reservation;
    }
}
