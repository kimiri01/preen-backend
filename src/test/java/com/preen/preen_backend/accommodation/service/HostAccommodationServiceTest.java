package com.preen.preen_backend.accommodation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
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

import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.common.storage.StorageClient;
import com.preen.preen_backend.accommodation.entity.AccommodationStatusHistory;
import com.preen.preen_backend.accommodation.entity.Room;
import com.preen.preen_backend.accommodation.entity.Room.RoomStatus;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.RoomResponse;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.RoomStatusUpdateRequest;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationStatusHistoryRepository;
import com.preen.preen_backend.accommodation.repository.RoomImageRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.host.dto.HostDtos.BusinessInfo;
import com.preen.preen_backend.host.service.HostService;

/**
 * 호스트 객실 판매 상태 변경 단위 테스트.
 */
class HostAccommodationServiceTest {

	private static final Long HOST_USER_ID = 7L;
	private static final Long BUSINESS_ID = 100L;
	private static final Long ACCOMMODATION_ID = 10L;
	private static final Long ROOM_ID = 20L;

	@Mock private AccommodationRepository accommodationRepository;
	@Mock private RoomRepository roomRepository;
	@Mock private RoomImageRepository roomImageRepository;
	@Mock private HostService hostService;
	@Mock private AccommodationQueryService queryService;
	@Mock private AccommodationStatusHistoryRepository statusHistoryRepository;

	// 사진 값 → key 변환. 테스트에서는 받은 값을 그대로 돌려준다.
	@Mock private StorageClient storageClient;

	@InjectMocks private HostAccommodationService service;

	@BeforeEach
	void setUp() {
		MockitoAnnotations.openMocks(this);
		when(storageClient.toKey(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(hostService.getBusinessOf(HOST_USER_ID)).thenReturn(new BusinessInfo(BUSINESS_ID, HOST_USER_ID));
		when(roomImageRepository.findByRoomIdInOrderBySortOrderAsc(List.of(ROOM_ID))).thenReturn(List.of());
		when(queryService.toRoomResponse(any(Room.class), any())).thenAnswer(inv -> {
			Room room = inv.getArgument(0);
			return new RoomResponse(room.getId(), room.getName(), room.getCapacity(), room.getMaxCapacity(),
					room.getExtraPersonFee(), room.getNightlyPrice(), room.getStatus(), inv.getArgument(1));
		});
	}

	@Test
	@DisplayName("판매 중지된 객실을 판매 중으로 바꾼다")
	void changeRoomStatus_activate() {
		givenAccommodation(accommodation(BUSINESS_ID, false));
		Room room = givenRoom(Room.createInactive(ACCOMMODATION_ID, "스탠다드", 2, 4, BigDecimal.ZERO, BigDecimal.TEN));

		RoomResponse response = service.changeRoomStatus(HOST_USER_ID, ACCOMMODATION_ID, ROOM_ID,
				new RoomStatusUpdateRequest(RoomStatus.ACTIVE));

		assertEquals(RoomStatus.ACTIVE, room.getStatus());
		assertEquals(RoomStatus.ACTIVE, response.status());
	}

	@Test
	@DisplayName("공개 중인 숙소라도 판매 객실이 2개 이상이면 하나를 중지할 수 있다")
	void changeRoomStatus_deactivateWhenOtherActiveRoomExists() {
		givenAccommodation(accommodation(BUSINESS_ID, true));
		Room room = givenRoom(Room.create(ACCOMMODATION_ID, "스탠다드", 2, 4, BigDecimal.ZERO, BigDecimal.TEN));
		when(roomRepository.countByAccommodationIdAndStatus(ACCOMMODATION_ID, RoomStatus.ACTIVE)).thenReturn(2L);

		service.changeRoomStatus(HOST_USER_ID, ACCOMMODATION_ID, ROOM_ID, new RoomStatusUpdateRequest(RoomStatus.INACTIVE));

		assertEquals(RoomStatus.INACTIVE, room.getStatus());
	}

	@Test
	@DisplayName("공개 중인 숙소의 마지막 판매 객실은 중지할 수 없다")
	void changeRoomStatus_lastActiveRoomOfListedAccommodation() {
		givenAccommodation(accommodation(BUSINESS_ID, true));
		Room room = givenRoom(Room.create(ACCOMMODATION_ID, "스탠다드", 2, 4, BigDecimal.ZERO, BigDecimal.TEN));
		when(roomRepository.countByAccommodationIdAndStatus(ACCOMMODATION_ID, RoomStatus.ACTIVE)).thenReturn(1L);

		BusinessException e = assertThrows(BusinessException.class, () -> service.changeRoomStatus(
				HOST_USER_ID, ACCOMMODATION_ID, ROOM_ID, new RoomStatusUpdateRequest(RoomStatus.INACTIVE)));

		assertEquals(AccommodationErrorCode.LAST_ACTIVE_ROOM, e.getErrorCode());
		assertEquals(RoomStatus.ACTIVE, room.getStatus());
	}

	@Test
	@DisplayName("공개 전 숙소는 마지막 판매 객실도 중지할 수 있다")
	void changeRoomStatus_lastActiveRoomOfDraftAccommodation() {
		givenAccommodation(accommodation(BUSINESS_ID, false));
		Room room = givenRoom(Room.create(ACCOMMODATION_ID, "스탠다드", 2, 4, BigDecimal.ZERO, BigDecimal.TEN));
		when(roomRepository.countByAccommodationIdAndStatus(ACCOMMODATION_ID, RoomStatus.ACTIVE)).thenReturn(1L);

		service.changeRoomStatus(HOST_USER_ID, ACCOMMODATION_ID, ROOM_ID, new RoomStatusUpdateRequest(RoomStatus.INACTIVE));

		assertEquals(RoomStatus.INACTIVE, room.getStatus());
	}

	@Test
	@DisplayName("다른 숙소의 객실이면 ROOM_NOT_FOUND")
	void changeRoomStatus_roomOfOtherAccommodation() {
		givenAccommodation(accommodation(BUSINESS_ID, false));
		givenRoom(Room.create(999L, "스탠다드", 2, 4, BigDecimal.ZERO, BigDecimal.TEN));

		BusinessException e = assertThrows(BusinessException.class, () -> service.changeRoomStatus(
				HOST_USER_ID, ACCOMMODATION_ID, ROOM_ID, new RoomStatusUpdateRequest(RoomStatus.INACTIVE)));

		assertEquals(AccommodationErrorCode.ROOM_NOT_FOUND, e.getErrorCode());
	}

	@Test
	@DisplayName("본인 숙소가 아니면 NOT_OWNER이고 객실을 조회하지 않는다")
	void changeRoomStatus_notOwner() {
		givenAccommodation(accommodation(999L, false));

		BusinessException e = assertThrows(BusinessException.class, () -> service.changeRoomStatus(
				HOST_USER_ID, ACCOMMODATION_ID, ROOM_ID, new RoomStatusUpdateRequest(RoomStatus.INACTIVE)));

		assertEquals(AccommodationErrorCode.NOT_OWNER, e.getErrorCode());
		verify(roomRepository, never()).findById(any());
	}

	@Test
	@DisplayName("숙소를 숨기면 호스트 ID와 LISTED → HIDDEN을 상태 변경 이력에 남긴다")
	void hide_recordsStatusHistory() {
		givenAccommodation(accommodation(BUSINESS_ID, true));

		service.hide(HOST_USER_ID, ACCOMMODATION_ID);

		ArgumentCaptor<AccommodationStatusHistory> captor = ArgumentCaptor.forClass(AccommodationStatusHistory.class);
		verify(statusHistoryRepository).save(captor.capture());
		AccommodationStatusHistory history = captor.getValue();
		assertEquals(HOST_USER_ID, history.getChangedBy());
		assertEquals(Accommodation.ListingStatus.LISTED, history.getPreviousStatus());
		assertEquals(Accommodation.ListingStatus.HIDDEN, history.getNewStatus());
	}

	// ===== 테스트용 데이터 만들기 =====

	private void givenAccommodation(Accommodation accommodation) {
		when(accommodationRepository.findByIdForUpdate(ACCOMMODATION_ID)).thenReturn(Optional.of(accommodation));
	}

	private Room givenRoom(Room room) {
		ReflectionTestUtils.setField(room, "id", ROOM_ID);
		when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(room));
		return room;
	}

	private static Accommodation accommodation(Long hostBusinessId, boolean listed) {
		Accommodation accommodation = Accommodation.create(hostBusinessId, 1L, 1L, "숙소", null, "주소", null, null,
				LocalTime.of(15, 0), LocalTime.of(11, 0), LocalDateTime.of(2026, 11, 1, 0, 0));
		ReflectionTestUtils.setField(accommodation, "id", ACCOMMODATION_ID);
		if (listed) {
			ReflectionTestUtils.setField(accommodation, "listingStatus", Accommodation.ListingStatus.LISTED);
		}
		return accommodation;
	}
}
