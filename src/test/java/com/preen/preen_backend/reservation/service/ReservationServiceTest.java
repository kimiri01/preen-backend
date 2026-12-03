package com.preen.preen_backend.reservation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.accommodation.dto.RefundPolicyResponse;
import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.accommodation.service.AccommodationQueryService;
import com.preen.preen_backend.auth.dto.MemberProfileResponse;
import com.preen.preen_backend.auth.service.MemberProfileQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.inventory.exception.InventoryErrorCode;
import com.preen.preen_backend.inventory.service.InventoryService;
import com.preen.preen_backend.reservation.domain.Reservation;
import com.preen.preen_backend.reservation.domain.Reservation.Status;
import com.preen.preen_backend.reservation.dto.ReservationDtos.CreateRequest;
import com.preen.preen_backend.reservation.dto.ReservationDtos.ReservationSummaryResponse;
import com.preen.preen_backend.reservation.exception.ReservationErrorCode;
import com.preen.preen_backend.reservation.repository.ReservationPriceItemRepository;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import tools.jackson.databind.ObjectMapper;

/**
 * 예약 서비스(ReservationService) 단위 테스트.
 * DB 없이 Repository·숙소 서비스를 가짜(mock)로 바꿔서, 목록 응답을 가볍게 만들고
 * 객실·숙소·숙소 사진을 예약마다가 아니라 한 번에 조회하는지, 예약 생성 때 실제 회원 정보를 쓰는지 검사합니다.
 */
class ReservationServiceTest {

    private static final Long USER_ID = 7L;

    @Mock private ReservationRepository reservationRepository;
    @Mock private ReservationPriceItemRepository priceItemRepository;
    @Mock private AccommodationQueryService accommodationQueryService;
    @Mock private RefundInfoProvider refundInfoProvider;
    @Mock private MemberProfileQueryService memberProfileQueryService;
    @Mock private InventoryService inventoryService;
    @Mock private ObjectMapper objectMapper;

    // 테스트에 쓰지 않는 나머지 의존성(이벤트·트랜잭션 등) 자리에는 null이 들어갑니다.
    @InjectMocks private ReservationService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        // record라 mock 대신 실제 값을 넣습니다
        ReflectionTestUtils.setField(service, "properties", new ReservationProperties(Duration.ofMinutes(10)));
    }

    @Test
    @DisplayName("예약 생성: 성인이 아니면 ADULT_ONLY이고 객실은 조회하지 않는다")
    void createRejectsMinor() {
        when(memberProfileQueryService.getProfile(USER_ID))
                .thenReturn(new MemberProfileResponse("김미성", "010-1111-2222", false));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.create(USER_ID, createRequest(null, null)));

        assertEquals(ReservationErrorCode.ADULT_ONLY, exception.getErrorCode());
        verifyNoInteractions(accommodationQueryService);
    }

    @Test
    @DisplayName("예약 생성: 예약자 이름·전화번호를 비우면 실제 회원 정보로 저장한다")
    void createUsesMemberContactWhenGuestInfoIsEmpty() {
        when(memberProfileQueryService.getProfile(USER_ID))
                .thenReturn(new MemberProfileResponse("김예약", "010-2222-3333", true));
        givenBookableRoom();
        // 저장한 예약만 확인하면 되므로, 재고 선점 단계에서 멈춥니다
        when(inventoryService.hold(any(), any(), any(), any(), any()))
                .thenThrow(new BusinessException(InventoryErrorCode.SOLD_OUT));

        assertThrows(BusinessException.class, () -> service.create(USER_ID, createRequest(null, null)));

        ArgumentCaptor<Reservation> saved = ArgumentCaptor.forClass(Reservation.class);
        verify(reservationRepository).save(saved.capture());
        assertEquals("김예약", saved.getValue().getGuestName());
        assertEquals("010-2222-3333", saved.getValue().getGuestPhone());
    }

    @Test
    @DisplayName("예약 생성: 회원 전화번호가 없고 요청에도 없으면 가짜 번호 대신 null로 저장한다")
    void createStoresNullPhoneWhenMemberHasNone() {
        when(memberProfileQueryService.getProfile(USER_ID))
                .thenReturn(new MemberProfileResponse("김예약", null, true));
        givenBookableRoom();
        when(inventoryService.hold(any(), any(), any(), any(), any()))
                .thenThrow(new BusinessException(InventoryErrorCode.SOLD_OUT));

        assertThrows(BusinessException.class, () -> service.create(USER_ID, createRequest("박손님", null)));

        ArgumentCaptor<Reservation> saved = ArgumentCaptor.forClass(Reservation.class);
        verify(reservationRepository).save(saved.capture());
        assertEquals("박손님", saved.getValue().getGuestName());
        assertNull(saved.getValue().getGuestPhone());
    }

    @Test
    @DisplayName("목록은 객실·숙소·숙소 사진을 한 번씩만 모아 조회하고, 목록에 필요한 필드만 담는다")
    void getMineLoadsRoomsAndImagesOnce() {
        // given: 1번 객실(10번 숙소) 예약 2건, 2번 객실(11번 숙소) 예약 1건
        Reservation first = reservation(100L, 1L, "R0001");
        Reservation second = reservation(101L, 1L, "R0002");
        Reservation third = reservation(102L, 2L, "R0003");
        when(reservationRepository.findByUserId(eq(USER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(first, second, third), PageRequest.of(0, 20), 3));
        when(accommodationQueryService.getRoomInfos(List.of(1L, 2L))).thenReturn(Map.of(
                1L, roomInfo(1L, 10L, "제주 스테이", "오션뷰"),
                2L, roomInfo(2L, 11L, "부산 스테이", "가든")));
        // 10번 숙소만 사진이 있다
        when(accommodationQueryService.getMainImageUrls(any())).thenReturn(Map.of(10L, "jeju.jpg"));

        // when
        PageResponse<ReservationSummaryResponse> result = service.getMine(USER_ID, null, 0, 20);

        // then: 예약 순서 그대로 3건
        assertEquals(List.of("R0001", "R0002", "R0003"),
                result.content().stream().map(ReservationSummaryResponse::reservationNo).toList());

        ReservationSummaryResponse jeju = result.content().get(0);
        assertEquals(100L, jeju.id());
        assertEquals(10L, jeju.accommodationId());
        assertEquals("제주 스테이", jeju.accommodationName());
        assertEquals("jeju.jpg", jeju.accommodationImageUrl());
        assertEquals(1L, jeju.roomId());
        assertEquals("오션뷰", jeju.roomName());
        assertEquals("PENDING", jeju.status());

        ReservationSummaryResponse busan = result.content().get(2);
        assertEquals("부산 스테이", busan.accommodationName());
        assertNull(busan.accommodationImageUrl()); // 사진 없는 숙소는 null (프론트가 기본 이미지로 표시)

        // 객실 ID는 중복 없이 한 번에 넘기고, 예약마다 조회(getRoomInfo)하지 않는다
        verify(accommodationQueryService, times(1)).getRoomInfos(List.of(1L, 2L));
        verify(accommodationQueryService, never()).getRoomInfo(any());
        // 숙소 사진도 숙소 ID를 중복 없이 모아 한 번만 조회한다
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> accommodationIds = ArgumentCaptor.forClass(Collection.class);
        verify(accommodationQueryService, times(1)).getMainImageUrls(accommodationIds.capture());
        assertEquals(2, accommodationIds.getValue().size());
        assertEquals(Set.of(10L, 11L), Set.copyOf(accommodationIds.getValue()));
        // 목록에서 안 쓰는 요금 항목·환불 내역은 조회하지 않는다
        verifyNoInteractions(priceItemRepository, refundInfoProvider);
    }

    @Test
    @DisplayName("상태를 넘기면 그 상태의 예약만 조회한다")
    void getMineFiltersByStatus() {
        when(reservationRepository.findByUserIdAndStatus(eq(USER_ID), eq(Status.CONFIRMED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        PageResponse<ReservationSummaryResponse> result = service.getMine(USER_ID, Status.CONFIRMED, 0, 20);

        assertEquals(0, result.totalElements());
        verify(reservationRepository, never()).findByUserId(any(), any());
    }

    // ===== 테스트용 데이터 만들기 =====

    private static Reservation reservation(Long id, Long roomId, String reservationNo) {
        Reservation reservation = Reservation.pending(reservationNo, USER_ID, roomId, 1L,
                LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 12), 2, "홍길동", "010-0000-0000", "{}",
                LocalDateTime.of(2026, 12, 1, 10, 0), LocalDateTime.of(2026, 12, 1, 10, 10));
        ReflectionTestUtils.setField(reservation, "id", id); // id는 DB가 만들기 때문에 직접 넣어 줍니다
        ReflectionTestUtils.setField(reservation, "totalPrice", new BigDecimal("240000"));
        return reservation;
    }

    // 10번 숙소의 1번 객실이 판매 중이고 환불정책이 있으며, 요청한 회원은 숙소 주인이 아니다
    private void givenBookableRoom() {
        when(accommodationQueryService.getRoomInfo(1L)).thenReturn(roomInfo(1L, 10L, "제주 스테이", "오션뷰"));
        when(accommodationQueryService.isOwnedBy(10L, USER_ID)).thenReturn(false);
        when(accommodationQueryService.getActiveRefundPolicy(10L))
                .thenReturn(Optional.of(new RefundPolicyResponse(1L, "v1", null, List.of())));
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static CreateRequest createRequest(String guestName, String guestPhone) {
        LocalDate checkIn = LocalDate.now().plusDays(10);
        return new CreateRequest(1L, checkIn, checkIn.plusDays(2), 2, guestName, guestPhone);
    }

    private static RoomInfo roomInfo(Long roomId, Long accommodationId, String accommodationName, String roomName) {
        return new RoomInfo(roomId, accommodationId, accommodationName, roomName, 2, 4,
                new BigDecimal("20000"), new BigDecimal("120000"), true);
    }
}
