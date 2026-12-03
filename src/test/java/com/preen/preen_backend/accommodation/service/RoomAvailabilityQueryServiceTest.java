package com.preen.preen_backend.accommodation.service;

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
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.accommodation.domain.Accommodation;
import com.preen.preen_backend.accommodation.domain.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.domain.Room;
import com.preen.preen_backend.accommodation.domain.RoomImage;
import com.preen.preen_backend.accommodation.dto.RoomAvailabilityDtos.AvailabilityResponse;
import com.preen.preen_backend.accommodation.dto.RoomAvailabilityDtos.RoomAvailability;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.RoomImageRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.inventory.exception.InventoryErrorCode;
import com.preen.preen_backend.inventory.service.InventoryService;
import com.preen.preen_backend.inventory.service.InventoryService.StaySummary;

/**
 * 객실 예약 가능 여부 조회(RoomAvailabilityQueryService) 단위 테스트.
 * DB 없이 Repository·재고 서비스를 가짜(mock)로 바꿔서, 객실 정보와 재고 요약을 맞게 합치는지 검사합니다.
 */
class RoomAvailabilityQueryServiceTest {

	private static final Long ACCOMMODATION_ID = 10L;
	private static final LocalDate CHECK_IN = LocalDate.of(2026, 12, 10);
	private static final LocalDate CHECK_OUT = LocalDate.of(2026, 12, 12);

	private final AccommodationRepository accommodationRepository = mock(AccommodationRepository.class);
	private final RoomRepository roomRepository = mock(RoomRepository.class);
	private final RoomImageRepository roomImageRepository = mock(RoomImageRepository.class);
	private final InventoryService inventoryService = mock(InventoryService.class);
	// 현재 시각: UTC 2026-12-09 15:30 = 한국 시간 2026-12-10 00:30
	private final Clock clock = Clock.fixed(Instant.parse("2026-12-09T15:30:00Z"), ZoneOffset.UTC);

	private final RoomAvailabilityQueryService service = new RoomAvailabilityQueryService(
			accommodationRepository, roomRepository, roomImageRepository, inventoryService, clock);

	@Test
	@DisplayName("활성 객실마다 객실 정보·대표 사진·재고 요약을 합쳐 돌려주고, 판매 중지 객실은 뺀다")
	void getCombinesRoomsWithSummaryAndImages() {
		// given: 공개 숙소에 활성 객실 2개와 판매 중지 객실 1개가 있다
		listedAccommodation();
		Room ocean = room(1L, "오션뷰", "120000");
		Room garden = room(2L, "가든", "90000");
		Room stopped = room(3L, "중지 객실", "80000");
		ReflectionTestUtils.setField(stopped, "status", Room.RoomStatus.INACTIVE);
		when(roomRepository.findByAccommodationIdOrderByIdAsc(ACCOMMODATION_ID))
				.thenReturn(List.of(ocean, garden, stopped));
		when(inventoryService.summarize(List.of(1L, 2L), CHECK_IN, CHECK_OUT)).thenReturn(Map.of(
				1L, new StaySummary(true, 2, new BigDecimal("250000")),
				2L, new StaySummary(false, null, null)));
		// 1번 객실은 사진 2장(정렬순), 2번 객실은 사진 없음
		when(roomImageRepository.findByRoomIdInOrderBySortOrderAsc(List.of(1L, 2L))).thenReturn(List.of(
				RoomImage.of(1L, "ocean-main.jpg", 0),
				RoomImage.of(1L, "ocean-bath.jpg", 1)));

		// when
		AvailabilityResponse response = service.get(ACCOMMODATION_ID, CHECK_IN, CHECK_OUT);

		// then
		assertEquals(2, response.nights());
		assertEquals(List.of(1L, 2L), response.rooms().stream().map(RoomAvailability::roomId).toList());

		RoomAvailability first = response.rooms().get(0);
		assertTrue(first.available());
		assertEquals(2, first.remainingRooms());
		assertEquals(new BigDecimal("250000"), first.totalPrice());
		assertEquals(new BigDecimal("120000"), first.nightlyPrice());
		assertEquals("ocean-main.jpg", first.imageUrl()); // 첫 번째 사진이 대표 사진

		RoomAvailability second = response.rooms().get(1);
		assertFalse(second.available());
		assertNull(second.totalPrice());
		assertEquals(new BigDecimal("90000"), second.nightlyPrice()); // 마감 객실도 기본 요금은 내려준다
		assertNull(second.imageUrl());
	}

	@Test
	@DisplayName("없거나 공개되지 않은 숙소는 ACCOMMODATION_NOT_FOUND(404)이고, 재고를 조회하지 않는다")
	void getThrowsNotFoundWhenNotListed() {
		Accommodation hidden = accommodation();
		ReflectionTestUtils.setField(hidden, "listingStatus", ListingStatus.HIDDEN); // 상태 전이 메서드만 있어 테스트에서는 직접 넣는다
		when(accommodationRepository.findById(ACCOMMODATION_ID)).thenReturn(Optional.of(hidden));

		BusinessException exception = assertThrows(BusinessException.class,
				() -> service.get(ACCOMMODATION_ID, CHECK_IN, CHECK_OUT));

		assertEquals(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND, exception.getErrorCode());
		verify(inventoryService, never()).summarize(any(), any(), any());
	}

	@Test
	@DisplayName("체크인이 한국 날짜 기준 오늘보다 이전이면 INVALID_DATE_RANGE (UTC 날짜가 아니라 KST로 판단)")
	void getRejectsPastCheckInByKoreanDate() {
		listedAccommodation();

		// UTC로는 오늘(12-09)이지만 한국은 이미 12-10이라 어제가 된다
		BusinessException exception = assertThrows(BusinessException.class,
				() -> service.get(ACCOMMODATION_ID, LocalDate.of(2026, 12, 9), CHECK_OUT));

		assertEquals(InventoryErrorCode.INVALID_DATE_RANGE, exception.getErrorCode());
	}

	@Test
	@DisplayName("활성 객실이 없어도 날짜 검증(summarize)을 거친 뒤 빈 목록을 돌려주고, 사진은 조회하지 않는다")
	void getReturnsEmptyRoomsAfterDateValidation() {
		listedAccommodation();
		when(roomRepository.findByAccommodationIdOrderByIdAsc(ACCOMMODATION_ID)).thenReturn(List.of());
		when(inventoryService.summarize(List.of(), CHECK_IN, CHECK_OUT)).thenReturn(Map.of());

		AvailabilityResponse response = service.get(ACCOMMODATION_ID, CHECK_IN, CHECK_OUT);

		assertTrue(response.rooms().isEmpty());
		verify(inventoryService).summarize(List.of(), CHECK_IN, CHECK_OUT);
		verify(roomImageRepository, never()).findByRoomIdInOrderBySortOrderAsc(any());
	}

	// ===== 테스트용 데이터 만들기 =====

	private void listedAccommodation() {
		Accommodation accommodation = accommodation();
		ReflectionTestUtils.setField(accommodation, "listingStatus", ListingStatus.LISTED); // 상태 전이 메서드만 있어 테스트에서는 직접 넣는다
		when(accommodationRepository.findById(ACCOMMODATION_ID)).thenReturn(Optional.of(accommodation));
	}

	private static Accommodation accommodation() {
		Accommodation accommodation = Accommodation.create(100L, 2L, 1L, "테스트 스테이", "소개",
				"제주시 애월읍 1", BigDecimal.ZERO, BigDecimal.ZERO,
				LocalTime.of(15, 0), LocalTime.of(11, 0), LocalDateTime.of(2026, 11, 1, 0, 0));
		ReflectionTestUtils.setField(accommodation, "id", ACCOMMODATION_ID); // id는 DB가 만들기 때문에 직접 넣어 줍니다
		return accommodation;
	}

	private static Room room(Long id, String name, String nightlyPrice) {
		Room room = Room.create(ACCOMMODATION_ID, name, 2, 4, new BigDecimal("20000"), new BigDecimal(nightlyPrice));
		ReflectionTestUtils.setField(room, "id", id);
		return room;
	}
}
