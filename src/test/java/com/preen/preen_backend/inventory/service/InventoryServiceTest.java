package com.preen.preen_backend.inventory.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.accommodation.service.AccommodationOwnerQueryService;
import com.preen.preen_backend.accommodation.service.RoomQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.inventory.entity.RoomInventory;
import com.preen.preen_backend.inventory.exception.InventoryErrorCode;
import com.preen.preen_backend.inventory.repository.InventoryHoldRepository;
import com.preen.preen_backend.inventory.repository.RoomInventoryRepository;
import com.preen.preen_backend.inventory.service.InventoryService.StaySummary;

/**
 * 객실 재고 요약(InventoryService.summarize / summarizeRoom) 단위 테스트.
 * DB 없이 재고 행을 직접 만들어서, 예약 가능 여부·최소 잔여·기간 요금 계산만 검사합니다.
 */
class InventoryServiceTest {

    private static final Long ROOM_ID = 1L;
    private static final LocalDate CHECK_IN = LocalDate.of(2026, 12, 10);

    private final InventoryHoldRepository holdRepository = mock(InventoryHoldRepository.class);
    private final RoomInventoryRepository inventoryRepository = mock(RoomInventoryRepository.class);
    private final InventoryService service = new InventoryService(holdRepository, inventoryRepository,
            mock(RoomQueryService.class),
            mock(AccommodationOwnerQueryService.class), mock(InventoryProperties.class));

    // ===== summarizeRoom: 객실 하나의 판단 =====

    @Test
    @DisplayName("모든 숙박일이 판매 중이고 잔여가 있으면 예약 가능, 최소 잔여와 날짜별 요금 합계를 돌려준다")
    void availableWhenEveryNightIsOpen() {
        // given: 2박. 첫날 잔여 3, 둘째 날 잔여 1 (예약 1 + 선점 1)
        List<RoomInventory> rows = List.of(
                night(CHECK_IN, 3, 0, 0, "100000.00", false),
                night(CHECK_IN.plusDays(1), 3, 1, 1, "120000.50", false));

        // when
        StaySummary summary = InventoryService.summarizeRoom(rows, 2);

        // then: 선점(held)도 잔여에서 빠지고, 요금은 소수점까지 그대로 더한다
        assertTrue(summary.available());
        assertEquals(1, summary.remainingRooms());
        assertEquals(new BigDecimal("220000.50"), summary.totalPrice());
    }

    @Test
    @DisplayName("재고 행이 없는 날이 있으면 예약 불가, 잔여·요금은 null")
    void unavailableWhenNightIsMissing() {
        // given: 2박인데 첫날 재고 행만 있다
        List<RoomInventory> rows = List.of(night(CHECK_IN, 3, 0, 0, "100000", false));

        StaySummary summary = InventoryService.summarizeRoom(rows, 2);

        assertUnavailable(summary);
    }

    @Test
    @DisplayName("판매 마감(is_closed)인 날이 있으면 잔여가 남아 있어도 예약 불가")
    void unavailableWhenNightIsClosed() {
        List<RoomInventory> rows = List.of(
                night(CHECK_IN, 3, 0, 0, "100000", false),
                night(CHECK_IN.plusDays(1), 3, 0, 0, "100000", true));

        StaySummary summary = InventoryService.summarizeRoom(rows, 2);

        assertUnavailable(summary);
    }

    @Test
    @DisplayName("잔여가 0인 날(예약+선점 = 전체)이 있으면 예약 불가")
    void unavailableWhenNightIsSoldOut() {
        List<RoomInventory> rows = List.of(
                night(CHECK_IN, 3, 0, 0, "100000", false),
                night(CHECK_IN.plusDays(1), 2, 1, 1, "100000", false));

        StaySummary summary = InventoryService.summarizeRoom(rows, 2);

        assertUnavailable(summary);
    }

    // ===== summarize: 여러 객실 + 날짜 검증 =====

    @Test
    @DisplayName("객실마다 요약을 만들고, 재고 행이 하나도 없는 객실도 예약 불가로 결과에 넣는다")
    void summarizeEveryRequestedRoom() {
        // given: 1번 객실만 재고가 있고 2번 객실은 재고 행이 없다
        when(inventoryRepository.findForStay(List.of(1L, 2L), CHECK_IN, CHECK_IN.plusDays(1)))
                .thenReturn(List.of(night(CHECK_IN, 2, 0, 0, "90000", false)));

        Map<Long, StaySummary> result = service.summarize(List.of(1L, 2L), CHECK_IN, CHECK_IN.plusDays(1));

        assertTrue(result.get(1L).available());
        assertFalse(result.get(2L).available());
    }

    @Test
    @DisplayName("객실이 없어도 날짜를 먼저 검증하고, 정상 날짜면 재고를 조회하지 않고 빈 결과를 돌려준다")
    void summarizeValidatesDatesEvenWithoutRooms() {
        // 체크아웃이 체크인과 같으면 날짜 오류
        BusinessException sameDay = assertThrows(BusinessException.class,
                () -> service.summarize(List.of(), CHECK_IN, CHECK_IN));
        assertEquals(InventoryErrorCode.INVALID_DATE_RANGE, sameDay.getErrorCode());

        // 31박은 최대 박수(30박) 초과
        BusinessException tooLong = assertThrows(BusinessException.class,
                () -> service.summarize(List.of(), CHECK_IN, CHECK_IN.plusDays(31)));
        assertEquals(InventoryErrorCode.DATE_RANGE_TOO_LONG, tooLong.getErrorCode());

        // 정상 날짜 + 객실 없음 → 빈 결과, DB 조회 없음
        assertTrue(service.summarize(List.of(), CHECK_IN, CHECK_IN.plusDays(30)).isEmpty());
        verify(inventoryRepository, never()).findForStay(any(), any(), any());
    }

    // ===== 테스트용 데이터 만들기 =====

    /** 하루치 재고 행. booked·held는 조건부 UPDATE로만 바뀌는 값이라 직접 넣어 줍니다. */
    private static RoomInventory night(LocalDate date, int total, int booked, int held, String price,
                                       boolean closed) {
        RoomInventory inventory = RoomInventory.create(ROOM_ID, date, total, new BigDecimal(price), closed);
        ReflectionTestUtils.setField(inventory, "bookedCount", booked);
        ReflectionTestUtils.setField(inventory, "heldCount", held);
        return inventory;
    }

    private static void assertUnavailable(StaySummary summary) {
        assertFalse(summary.available());
        assertNull(summary.remainingRooms());
        assertNull(summary.totalPrice());
    }
}
