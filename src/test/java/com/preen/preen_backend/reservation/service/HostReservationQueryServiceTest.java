package com.preen.preen_backend.reservation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.accommodation.service.AccommodationOwnerQueryService;
import com.preen.preen_backend.accommodation.service.RoomQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.reservation.entity.Reservation;
import com.preen.preen_backend.reservation.dto.ReservationDtos.HostReservationDetail;
import com.preen.preen_backend.reservation.dto.ReservationDtos.HostReservationSearch;
import com.preen.preen_backend.reservation.exception.ReservationErrorCode;
import com.preen.preen_backend.reservation.repository.ReservationPriceItemRepository;
import com.preen.preen_backend.reservation.repository.ReservationRepository;

/**
 * 호스트 예약 목록·상세 조회(HostReservationQueryService) 단위 테스트.
 */
class HostReservationQueryServiceTest {

    private static final Long HOST_USER_ID = 7L;
    private static final String RESERVATION_NO = "R20261201ABCD";
    private static final Long RESERVATION_ID = 1L;
    private static final Long ROOM_ID = 20L;
    private static final Long ACCOMMODATION_ID = 10L;

    @Mock private ReservationRepository reservationRepository;
    @Mock private ReservationPriceItemRepository priceItemRepository;
    @Mock private RoomQueryService roomQueryService;
    @Mock private AccommodationOwnerQueryService accommodationOwnerQueryService;
    @Mock private RefundInfoProvider refundInfoProvider;

    @InjectMocks private HostReservationQueryService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        Reservation reservation = reservation();
        when(reservationRepository.findById(RESERVATION_ID)).thenReturn(Optional.of(reservation));
        when(roomQueryService.getRoomInfo(ROOM_ID)).thenReturn(new RoomInfo(ROOM_ID, ACCOMMODATION_ID,
                "북촌 한옥스테이", "온돌방", 2, 4, BigDecimal.ZERO, new BigDecimal("100000"), true));
    }

    @Test
    @DisplayName("본인 숙소의 예약이면 상세를 돌려준다")
    void getDetailForHost_owner() {
        when(accommodationOwnerQueryService.isOwnedBy(ACCOMMODATION_ID, HOST_USER_ID)).thenReturn(true);
        when(priceItemRepository.findByReservationIdInOrderByIdAsc(List.of(RESERVATION_ID))).thenReturn(List.of());
        when(refundInfoProvider.findByReservationIds(List.of(RESERVATION_ID))).thenReturn(Map.of());

        HostReservationDetail detail = service.getDetailForHost(HOST_USER_ID, RESERVATION_ID);

        assertEquals(RESERVATION_ID, detail.id());
        assertEquals(RESERVATION_NO, detail.reservationNo());
        assertEquals(ACCOMMODATION_ID, detail.accommodationId());
        assertEquals("온돌방", detail.roomName());
    }

    @Test
    @DisplayName("남의 숙소 예약이면 없는 예약(RESERVATION_NOT_FOUND)으로 응답하고 요금 항목은 조회하지 않는다")
    void getDetailForHost_notOwner() {
        when(accommodationOwnerQueryService.isOwnedBy(ACCOMMODATION_ID, HOST_USER_ID)).thenReturn(false);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.getDetailForHost(HOST_USER_ID, RESERVATION_ID));

        assertEquals(ReservationErrorCode.RESERVATION_NOT_FOUND, exception.getErrorCode());
        verify(priceItemRepository, never()).findByReservationIdInOrderByIdAsc(any());
    }

    @Test
    @DisplayName("없는 예약 ID면 RESERVATION_NOT_FOUND")
    void getDetailForHost_notFound() {
        Long unknownId = 999L;
        when(reservationRepository.findById(unknownId)).thenReturn(Optional.empty());

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.getDetailForHost(HOST_USER_ID, unknownId));

        assertEquals(ReservationErrorCode.RESERVATION_NOT_FOUND, exception.getErrorCode());
        verify(accommodationOwnerQueryService, never()).isOwnedBy(any(), any());
    }

    @Test
    @DisplayName("체크인 기간의 시작일이 종료일보다 늦으면 INVALID_SEARCH_RANGE")
    void getForHost_invalidRange() {
        HostReservationSearch search = new HostReservationSearch(null, null,
                LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 10));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.getForHost(HOST_USER_ID, search, 0, 20));

        assertEquals(ReservationErrorCode.INVALID_SEARCH_RANGE, exception.getErrorCode());
        verify(accommodationOwnerQueryService, never()).getRoomIdsOfHost(any(), any());
    }

    // ===== 테스트용 데이터 만들기 =====

    private static Reservation reservation() {
        Reservation reservation = mock(Reservation.class);
        when(reservation.getId()).thenReturn(RESERVATION_ID);
        when(reservation.getReservationNo()).thenReturn(RESERVATION_NO);
        when(reservation.getRoomId()).thenReturn(ROOM_ID);
        when(reservation.getStatus()).thenReturn(Reservation.Status.CONFIRMED);
        return reservation;
    }
}
