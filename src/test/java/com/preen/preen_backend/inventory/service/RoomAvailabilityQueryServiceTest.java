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
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.service.AccommodationQueryService;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.inventory.dto.RoomAvailabilityDtos.AvailabilityResponse;
import com.preen.preen_backend.inventory.dto.RoomAvailabilityDtos.RoomAvailability;
import com.preen.preen_backend.inventory.exception.InventoryErrorCode;
import com.preen.preen_backend.inventory.service.InventoryService.StaySummary;

/**
 * 객실 예약 가능 여부 조회(RoomAvailabilityQueryService) 단위 테스트.
 * DB 없이 숙소 조회 서비스·재고 서비스를 가짜(mock)로 바꿔서, 객실 정보와 재고 요약을 맞게 합치는지 검사합니다.
 */
class RoomAvailabilityQueryServiceTest {

	private static final Long ACCOMMODATION_ID = 10L;
	private static final LocalDate CHECK_IN = LocalDate.of(2026, 12, 10);
	private static final LocalDate CHECK_OUT = LocalDate.of(2026, 12, 12);

	private final AccommodationQueryService accommodationQueryService = mock(AccommodationQueryService.class);
	private final InventoryService inventoryService = mock(InventoryService.class);
	// 현재 시각: UTC 2026-12-09 15:30 = 한국 시간 2026-12-10 00:30
	private final Clock clock = Clock.fixed(Instant.parse("2026-12-09T15:30:00Z"), ZoneOffset.UTC);

	private final RoomAvailabilityQueryService service = new RoomAvailabilityQueryService(
			accommodationQueryService, inventoryService, clock);

	@Test
	@DisplayName("활성 객실마다 객실 정보·대표 사진·재고 요약을 합쳐 돌려준다")
	void getCombinesRoomsWithSummaryAndImages() {
		// given: 공개 숙소의 활성 객실 2개 (판매 중지 객실은 숙소 조회 서비스가 이미 뺀다)
		when(accommodationQueryService.getActiveRoomsOfListedAccommodation(ACCOMMODATION_ID))
				.thenReturn(List.of(room(1L, "오션뷰", "120000"), room(2L, "가든", "90000")));
		when(inventoryService.summarize(List.of(1L, 2L), CHECK_IN, CHECK_OUT)).thenReturn(Map.of(
				1L, new StaySummary(true, 2, new BigDecimal("250000")),
				2L, new StaySummary(false, null, null)));
		// 1번 객실만 대표 사진이 있다
		when(accommodationQueryService.getRoomMainImageUrls(List.of(1L, 2L)))
				.thenReturn(Map.of(1L, "ocean-main.jpg"));

		// when
		AvailabilityResponse response = service.get(ACCOMMODATION_ID, CHECK_IN, CHECK_OUT);

		// then
		assertEquals(2, response.nights());
		assertEquals(List.of(1L, 2L), response.rooms().stream().map(RoomAvailability::roomId).toList());

		RoomAvailability first = response.rooms().get(0);
		assertEquals("오션뷰", first.roomName());
		assertEquals(2, first.capacity());
		assertEquals(4, first.maxCapacity());
		assertEquals(new BigDecimal("20000"), first.extraPersonFee());
		assertTrue(first.available());
		assertEquals(2, first.remainingRooms());
		assertEquals(new BigDecimal("250000"), first.totalPrice());
		assertEquals(new BigDecimal("120000"), first.nightlyPrice());
		assertEquals("ocean-main.jpg", first.imageUrl());

		RoomAvailability second = response.rooms().get(1);
		assertFalse(second.available());
		assertNull(second.totalPrice());
		assertEquals(new BigDecimal("90000"), second.nightlyPrice()); // 마감 객실도 기본 요금은 내려준다
		assertNull(second.imageUrl());
	}

	@Test
	@DisplayName("없거나 공개되지 않은 숙소는 ACCOMMODATION_NOT_FOUND(404)이고, 재고를 조회하지 않는다")
	void getThrowsNotFoundWhenNotListed() {
		when(accommodationQueryService.getActiveRoomsOfListedAccommodation(ACCOMMODATION_ID))
				.thenThrow(new BusinessException(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND));

		BusinessException exception = assertThrows(BusinessException.class,
				() -> service.get(ACCOMMODATION_ID, CHECK_IN, CHECK_OUT));

		assertEquals(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND, exception.getErrorCode());
		verify(inventoryService, never()).summarize(any(), any(), any());
	}

	@Test
	@DisplayName("체크인이 한국 날짜 기준 오늘보다 이전이면 INVALID_DATE_RANGE (UTC 날짜가 아니라 KST로 판단)")
	void getRejectsPastCheckInByKoreanDate() {
		when(accommodationQueryService.getActiveRoomsOfListedAccommodation(ACCOMMODATION_ID))
				.thenReturn(List.of(room(1L, "오션뷰", "120000")));

		// UTC로는 오늘(12-09)이지만 한국은 이미 12-10이라 어제가 된다
		BusinessException exception = assertThrows(BusinessException.class,
				() -> service.get(ACCOMMODATION_ID, LocalDate.of(2026, 12, 9), CHECK_OUT));

		assertEquals(InventoryErrorCode.INVALID_DATE_RANGE, exception.getErrorCode());
		verify(inventoryService, never()).summarize(any(), any(), any());
	}

	@Test
	@DisplayName("활성 객실이 없어도 날짜 검증(summarize)을 거친 뒤 빈 목록을 돌려주고, 사진은 조회하지 않는다")
	void getReturnsEmptyRoomsAfterDateValidation() {
		when(accommodationQueryService.getActiveRoomsOfListedAccommodation(ACCOMMODATION_ID)).thenReturn(List.of());
		when(inventoryService.summarize(List.of(), CHECK_IN, CHECK_OUT)).thenReturn(Map.of());

		AvailabilityResponse response = service.get(ACCOMMODATION_ID, CHECK_IN, CHECK_OUT);

		assertTrue(response.rooms().isEmpty());
		verify(inventoryService).summarize(List.of(), CHECK_IN, CHECK_OUT);
		verify(accommodationQueryService, never()).getRoomMainImageUrls(any());
	}

	// ===== 테스트용 데이터 만들기 =====

	private static RoomInfo room(Long roomId, String roomName, String nightlyPrice) {
		return new RoomInfo(roomId, ACCOMMODATION_ID, "테스트 스테이", roomName, 2, 4,
				new BigDecimal("20000"), new BigDecimal(nightlyPrice), true);
	}
}
