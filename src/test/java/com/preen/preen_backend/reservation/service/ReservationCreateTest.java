package com.preen.preen_backend.reservation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.accommodation.dto.RefundDtos.RefundPolicyResponse;
import com.preen.preen_backend.accommodation.dto.RefundDtos.RefundRule;
import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.accommodation.service.AccommodationOwnerQueryService;
import com.preen.preen_backend.accommodation.service.AccommodationQueryService;
import com.preen.preen_backend.accommodation.service.RoomQueryService;
import com.preen.preen_backend.auth.service.UserProfileQueryService;
import com.preen.preen_backend.auth.service.UserProfileQueryService.UserProfile;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.inventory.dto.InventoryDtos.NightPrice;
import com.preen.preen_backend.inventory.service.InventoryService;
import com.preen.preen_backend.reservation.dto.ReservationDtos.CreateRequest;
import com.preen.preen_backend.reservation.dto.ReservationDtos.ReservationResponse;
import com.preen.preen_backend.reservation.entity.Reservation;
import com.preen.preen_backend.reservation.exception.ReservationErrorCode;
import com.preen.preen_backend.reservation.repository.ReservationPriceItemRepository;
import com.preen.preen_backend.reservation.repository.ReservationRepository;
import com.preen.preen_backend.reservation.repository.ReservationStatusHistoryRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 예약 생성(ReservationCommandService.create) 단위 테스트.
 * DB 없이 Repository·숙소·재고를 가짜(mock)로 바꿔서 생성 조건과 요금 계산을 검사합니다.
 */
class ReservationCreateTest {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final Long USER_ID = 7L;
    private static final Long ROOM_ID = 1L;
    private static final Long ACCOMMODATION_ID = 10L;
    private static final Long RESERVATION_ID = 100L;
    private static final LocalDate CHECK_IN = LocalDate.now(KST).plusDays(10);
    private static final LocalDate CHECK_OUT = CHECK_IN.plusDays(2);

    @Mock private ReservationRepository reservationRepository;
    @Mock private ReservationPriceItemRepository priceItemRepository;
    @Mock private ReservationStatusHistoryRepository historyRepository;
    @Mock private UserProfileQueryService userProfileQueryService;
    @Mock private AccommodationQueryService accommodationQueryService;
    @Mock private RoomQueryService roomQueryService;
    @Mock private AccommodationOwnerQueryService accommodationOwnerQueryService;
    @Mock private InventoryService inventoryService;
    @Mock private PaymentRefunder paymentRefunder;
    @Mock private RefundInfoProvider refundInfoProvider;
    @Mock private PaidAtProvider paidAtProvider;

    private ReservationCommandService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        ObjectMapper objectMapper = JsonMapper.builder().build();
        // 생성 응답은 상세 조회와 같은 변환을 쓰므로 진짜 ReservationQueryService에 가짜 의존성을 넣는다.
        ReservationQueryService queryService = new ReservationQueryService(reservationRepository,
                priceItemRepository, roomQueryService, refundInfoProvider, paidAtProvider, objectMapper);
        service = new ReservationCommandService(reservationRepository, priceItemRepository, historyRepository,
                userProfileQueryService, accommodationQueryService, roomQueryService, accommodationOwnerQueryService,
                inventoryService, paymentRefunder, queryService,
                new ReservationProperties(Duration.ofMinutes(10)), objectMapper);

        // 기본값: 성인 회원, 판매 중인 남의 숙소 객실(기준 2명, 최대 4명, 1인 추가 2만 원), 환불정책 있음
        when(userProfileQueryService.findProfile(USER_ID))
                .thenReturn(Optional.of(new UserProfile("홍길동", "010-1111-2222", LocalDate.of(1990, 1, 1))));
        when(roomQueryService.getRoomInfo(ROOM_ID)).thenReturn(room(true));
        when(accommodationOwnerQueryService.isOwnedBy(ACCOMMODATION_ID, USER_ID)).thenReturn(false);
        when(accommodationQueryService.getActiveRefundPolicy(ACCOMMODATION_ID)).thenReturn(Optional.of(
                new RefundPolicyResponse(1L, "v1", "환불 규정", List.of(new RefundRule(0, BigDecimal.ZERO)))));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(invocation -> {
            Reservation saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", RESERVATION_ID); // id는 DB가 만들기 때문에 직접 넣어 줍니다
            return saved;
        });
        when(inventoryService.hold(eq(RESERVATION_ID), eq(ROOM_ID), eq(CHECK_IN), eq(CHECK_OUT), any()))
                .thenReturn(List.of(new NightPrice(CHECK_IN, new BigDecimal("120000")),
                        new NightPrice(CHECK_IN.plusDays(1), new BigDecimal("120000"))));
    }

    @Test
    @DisplayName("PENDING으로 만들고 2박 객실 요금 + 추가 인원 요금(1명 × 2박)을 합산한다")
    void createReservation() {
        ReservationResponse response = service.create(USER_ID, request(CHECK_IN, CHECK_OUT, 3));

        assertEquals("PENDING", response.status());
        assertEquals("홍길동", response.guestName()); // 보내지 않은 이름은 회원 이름
        assertEquals(2, response.priceItems().size());
        assertEquals(0, new BigDecimal("280000").compareTo(response.totalPrice()));
        verify(historyRepository).save(any());
    }

    @Test
    @DisplayName("체크아웃이 체크인보다 늦지 않으면 INVALID_DATES")
    void invalidDates() {
        assertError(ReservationErrorCode.INVALID_DATES, request(CHECK_IN, CHECK_IN, 2));
    }

    @Test
    @DisplayName("만 19세가 안 된 회원은 ADULT_ONLY")
    void adultOnly() {
        when(userProfileQueryService.findProfile(USER_ID)).thenReturn(Optional.of(
                new UserProfile("홍길동", "010-1111-2222", LocalDate.now(KST).minusYears(18))));

        assertError(ReservationErrorCode.ADULT_ONLY, request(CHECK_IN, CHECK_OUT, 2));
    }

    @Test
    @DisplayName("본인 숙소의 객실은 SELF_RESERVATION_NOT_ALLOWED")
    void selfReservationNotAllowed() {
        when(accommodationOwnerQueryService.isOwnedBy(ACCOMMODATION_ID, USER_ID)).thenReturn(true);

        assertError(ReservationErrorCode.SELF_RESERVATION_NOT_ALLOWED, request(CHECK_IN, CHECK_OUT, 2));
    }

    @Test
    @DisplayName("판매하지 않는 객실은 ROOM_NOT_AVAILABLE")
    void roomNotAvailable() {
        when(roomQueryService.getRoomInfo(ROOM_ID)).thenReturn(room(false));

        assertError(ReservationErrorCode.ROOM_NOT_AVAILABLE, request(CHECK_IN, CHECK_OUT, 2));
    }

    @Test
    @DisplayName("최대 인원을 넘으면 GUEST_COUNT_EXCEEDED")
    void guestCountExceeded() {
        assertError(ReservationErrorCode.GUEST_COUNT_EXCEEDED, request(CHECK_IN, CHECK_OUT, 5));
    }

    private void assertError(ReservationErrorCode expected, CreateRequest request) {
        BusinessException error = assertThrows(BusinessException.class, () -> service.create(USER_ID, request));
        assertEquals(expected, error.getErrorCode());
        verify(reservationRepository, never()).save(any());
    }

    private static CreateRequest request(LocalDate checkIn, LocalDate checkOut, int guestCount) {
        return new CreateRequest(ROOM_ID, checkIn, checkOut, guestCount, null, null);
    }

    private static RoomInfo room(boolean sellable) {
        return new RoomInfo(ROOM_ID, ACCOMMODATION_ID, "제주 스테이", "오션뷰", 2, 4,
                new BigDecimal("20000"), new BigDecimal("120000"), sellable);
    }
}
