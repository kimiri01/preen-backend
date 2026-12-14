package com.preen.preen_backend.accommodation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.preen.preen_backend.common.storage.StorageClient;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.accommodation.dto.RoomInfo;
import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.entity.AccommodationImage;
import com.preen.preen_backend.accommodation.entity.Room;
import com.preen.preen_backend.accommodation.entity.RoomImage;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationImageRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.RoomImageRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;

/**
 * 다른 기능(예약·재고)이 쓰는 객실 정보·대표 사진 조회(RoomQueryService) 단위 테스트.
 * AccommodationQueryServiceTest에 있던 객실 조회 테스트를 옮겼습니다.
 */
class RoomQueryServiceTest {

	@Mock private RoomRepository roomRepository;
	@Mock private AccommodationRepository accommodationRepository;
	@Mock private AccommodationImageRepository accommodationImageRepository;
	@Mock private RoomImageRepository roomImageRepository;
    // 사진 key → URL 변환. 테스트에서는 받은 값을 그대로 돌려준다.
    @Mock private StorageClient storageClient;
	@InjectMocks private RoomQueryService service;

	@BeforeEach
    void setUp(){
        MockitoAnnotations.openMocks(this);
        when(storageClient.urlFor(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }
	// ===== 다른 feature용: 예약 생성·상세에서 객실 하나를 조회 =====

	@Test
	@DisplayName("객실 하나의 정보에 숙소 이름과 판매 가능 여부(객실 ACTIVE + 숙소 LISTED)를 담는다")
	void getRoomInfoReturnsRoomWithAccommodation() {
		when(roomRepository.findById(1L)).thenReturn(Optional.of(room(1L, 10L, "오션뷰")));
		when(accommodationRepository.findById(10L)).thenReturn(Optional.of(accommodation(10L, 1L, 1L, "제주 스테이")));

		RoomInfo room = service.getRoomInfo(1L);

		assertEquals("오션뷰", room.roomName());
		assertEquals("제주 스테이", room.accommodationName());
		assertTrue(room.sellable());
	}

	@Test
	@DisplayName("없는 객실이면 ROOM_NOT_FOUND(404)이고 숙소를 조회하지 않는다")
	void getRoomInfoRejectsMissingRoom() {
		when(roomRepository.findById(1L)).thenReturn(Optional.empty());

		BusinessException error = assertThrows(BusinessException.class, () -> service.getRoomInfo(1L));

		assertEquals(AccommodationErrorCode.ROOM_NOT_FOUND, error.getErrorCode());
		verify(accommodationRepository, never()).findById(any());
	}

	// ===== 다른 feature용: 예약 목록에서 여러 객실을 한 번에 조회 =====

	@Test
	@DisplayName("여러 객실 정보를 객실·숙소 한 번씩만 조회해서 객실 ID별로 돌려준다")
	void getRoomInfosLoadsRoomsAndAccommodationsOnce() {
		// given: 같은 숙소(10번)의 객실 2개
		when(roomRepository.findAllById(List.of(1L, 2L)))
				.thenReturn(List.of(room(1L, 10L, "오션뷰"), room(2L, 10L, "가든")));
		when(accommodationRepository.findAllById(List.of(10L)))
				.thenReturn(List.of(accommodation(10L, 1L, 1L, "제주 스테이")));

		// when
		Map<Long, RoomInfo> result = service.getRoomInfos(List.of(1L, 2L));

		// then: 객실 ID로 찾을 수 있고, 숙소 이름도 함께 담긴다
		assertEquals(Set.of(1L, 2L), result.keySet());
		assertEquals("오션뷰", result.get(1L).roomName());
		assertEquals("가든", result.get(2L).roomName());
		assertEquals(10L, result.get(2L).accommodationId());
		assertEquals("제주 스테이", result.get(2L).accommodationName());
		// 같은 숙소는 한 번만 조회한다 (예약마다 조회하던 N+1 방지)
		verify(roomRepository, times(1)).findAllById(any());
		verify(accommodationRepository, times(1)).findAllById(List.of(10L));
	}

	@Test
	@DisplayName("객실이나 숙소가 DB에 없으면 결과에서 빠지고, 빈 목록이면 DB를 조회하지 않는다")
	void getRoomInfosSkipsMissingRoomsAndEmptyInput() {
		// given: 3번 객실은 없고, 2번 객실의 숙소(99번)도 없다
		when(roomRepository.findAllById(List.of(1L, 2L, 3L)))
				.thenReturn(List.of(room(1L, 10L, "오션뷰"), room(2L, 99L, "숙소 없는 객실")));
		when(accommodationRepository.findAllById(List.of(10L, 99L)))
				.thenReturn(List.of(accommodation(10L, 1L, 1L, "제주 스테이")));

		// when & then: 객실·숙소가 모두 있는 1번만 남는다
		assertEquals(Set.of(1L), service.getRoomInfos(List.of(1L, 2L, 3L)).keySet());

		// 빈 목록이면 바로 빈 결과 (위에서 한 번 부른 것 외에 추가 조회 없음)
		assertTrue(service.getRoomInfos(List.of()).isEmpty());
		verify(roomRepository, times(1)).findAllById(any());
	}

	@Test
	@DisplayName("숙소별 대표 사진은 정렬 순서 첫 번째만 남기고, 사진이 없는 숙소는 결과에 없다")
	void getMainImageUrlsKeepsFirstImagePerAccommodation() {
		// given: 10번 숙소는 사진 2장(정렬순), 11번 숙소는 사진 없음
		when(accommodationImageRepository.findAllByAccommodationIdInOrderBySortOrderAsc(List.of(10L, 11L)))
				.thenReturn(List.of(
						AccommodationImage.of(10L, "stay-main.jpg", 0),
						AccommodationImage.of(10L, "stay-pool.jpg", 1)));

		// when & then
		assertEquals(Map.of(10L, "stay-main.jpg"), service.getMainImageUrls(List.of(10L, 11L)));

		// 빈 목록이면 DB를 조회하지 않는다
		assertTrue(service.getMainImageUrls(List.of()).isEmpty());
		verify(accommodationImageRepository, times(1)).findAllByAccommodationIdInOrderBySortOrderAsc(any());
	}

	// ===== 다른 feature용: 숙소 상세의 기간별 예약 가능 여부 조회(inventory)에서 쓰는 객실 조회 =====

	@Test
	@DisplayName("공개 숙소의 객실 중 판매 중(ACTIVE)인 것만 id 순으로 객실 정보로 돌려준다")
	void getActiveRoomsOfListedAccommodationSkipsInactiveRooms() {
		when(accommodationRepository.findById(10L))
				.thenReturn(Optional.of(accommodation(10L, 1L, 1L, "제주 스테이")));
		Room stopped = room(3L, 10L, "중지 객실");
		ReflectionTestUtils.setField(stopped, "status", Room.RoomStatus.INACTIVE);
		when(roomRepository.findByAccommodationIdOrderByIdAsc(10L))
				.thenReturn(List.of(room(1L, 10L, "오션뷰"), room(2L, 10L, "가든"), stopped));

		List<RoomInfo> result = service.getActiveRoomsOfListedAccommodation(10L);

		assertEquals(List.of(1L, 2L), result.stream().map(RoomInfo::roomId).toList());
		assertEquals("오션뷰", result.get(0).roomName());
		assertEquals("제주 스테이", result.get(0).accommodationName());
		assertEquals(new BigDecimal("120000"), result.get(0).nightlyPrice());
	}

	@Test
	@DisplayName("없거나 공개되지 않은 숙소는 ACCOMMODATION_NOT_FOUND(404)이고, 객실을 조회하지 않는다")
	void getActiveRoomsOfListedAccommodationRejectsHiddenAccommodation() {
		Accommodation hidden = accommodation(10L, 1L, 1L, "숨긴 스테이");
		ReflectionTestUtils.setField(hidden, "listingStatus", ListingStatus.HIDDEN);
		when(accommodationRepository.findById(10L)).thenReturn(Optional.of(hidden));
		when(accommodationRepository.findById(11L)).thenReturn(Optional.empty());

		BusinessException hiddenError = assertThrows(BusinessException.class,
				() -> service.getActiveRoomsOfListedAccommodation(10L));
		BusinessException missingError = assertThrows(BusinessException.class,
				() -> service.getActiveRoomsOfListedAccommodation(11L));

		assertEquals(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND, hiddenError.getErrorCode());
		assertEquals(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND, missingError.getErrorCode());
		verify(roomRepository, never()).findByAccommodationIdOrderByIdAsc(any());
	}

	@Test
	@DisplayName("객실별 대표 사진은 정렬 순서 첫 번째만 남기고, 사진이 없는 객실은 결과에 없다")
	void getRoomMainImageUrlsKeepsFirstImagePerRoom() {
		when(roomImageRepository.findByRoomIdInOrderBySortOrderAsc(List.of(1L, 2L))).thenReturn(List.of(
				RoomImage.of(1L, "ocean-main.jpg", 0),
				RoomImage.of(1L, "ocean-bath.jpg", 1)));

		assertEquals(Map.of(1L, "ocean-main.jpg"), service.getRoomMainImageUrls(List.of(1L, 2L)));

		// 빈 목록이면 DB를 조회하지 않는다
		assertTrue(service.getRoomMainImageUrls(List.of()).isEmpty());
		verify(roomImageRepository, times(1)).findByRoomIdInOrderBySortOrderAsc(any());
	}

	// ===== 테스트 도우미 =====

	private static Accommodation accommodation(Long id, Long regionId, Long categoryId, String name) {
		Accommodation accommodation = Accommodation.create(100L, regionId, categoryId, name, null, "주소",
				null, null, LocalTime.of(15, 0), LocalTime.of(11, 0), LocalDateTime.of(2026, 11, 1, 0, 0));
		ReflectionTestUtils.setField(accommodation, "id", id);
		ReflectionTestUtils.setField(accommodation, "listingStatus", ListingStatus.LISTED);
		return accommodation;
	}

	private static Room room(Long id, Long accommodationId, String name) {
		Room room = Room.create(accommodationId, name, 2, 4, new BigDecimal("20000"), new BigDecimal("120000"));
		ReflectionTestUtils.setField(room, "id", id);
		return room;
	}
}
