package com.preen.preen_backend.accommodation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.common.storage.StorageClient;
import com.preen.preen_backend.accommodation.entity.AccommodationStatusHistory;
import com.preen.preen_backend.accommodation.entity.Amenity;
import com.preen.preen_backend.accommodation.entity.Room;
import com.preen.preen_backend.accommodation.entity.Room.RoomStatus;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.AccommodationUpdateRequest;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.RoomCreateRequest;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.RoomResponse;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.RoomStatusUpdateRequest;
import com.preen.preen_backend.accommodation.dto.RefundDtos.RefundPolicyRequest;
import com.preen.preen_backend.accommodation.dto.RefundDtos.RefundRule;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationAmenityRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationCategoryRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationImageRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationStatusHistoryRepository;
import com.preen.preen_backend.accommodation.repository.AmenityRepository;
import com.preen.preen_backend.accommodation.repository.RefundPolicyRepository;
import com.preen.preen_backend.accommodation.repository.RegionRepository;
import com.preen.preen_backend.accommodation.repository.RoomImageRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.host.dto.HostDtos.BusinessInfo;
import com.preen.preen_backend.host.service.HostService;

/**
 * 호스트 숙소·객실·환불정책 등록·수정과 공개 상태 변경(HostAccommodationCommandService) 단위 테스트.
 */
class HostAccommodationCommandServiceTest {

	private static final Long HOST_USER_ID = 7L;
	private static final Long BUSINESS_ID = 100L;
	private static final Long ACCOMMODATION_ID = 10L;
	private static final Long ROOM_ID = 20L;

	@Mock private AccommodationRepository accommodationRepository;
	@Mock private RoomRepository roomRepository;
	@Mock private RoomImageRepository roomImageRepository;
	@Mock private HostService hostService;
	@Mock private HostAccommodationQueryService hostAccommodationQueryService;
	@Mock private AccommodationStatusHistoryRepository statusHistoryRepository;
	@Mock private RegionRepository regionRepository;
	@Mock private AccommodationCategoryRepository categoryRepository;
	@Mock private AmenityRepository amenityRepository;
	@Mock private AccommodationAmenityRepository accommodationAmenityRepository;
	@Mock private AccommodationImageRepository imageRepository;
	@Mock private RefundPolicyRepository refundPolicyRepository;

	// 사진 값 → key 변환. 테스트에서는 받은 값을 그대로 돌려준다.
	@Mock private StorageClient storageClient;

	@InjectMocks private HostAccommodationCommandService service;

	@BeforeEach
	void setUp() {
		MockitoAnnotations.openMocks(this);
		when(storageClient.toKey(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(hostService.getBusinessOf(HOST_USER_ID)).thenReturn(new BusinessInfo(BUSINESS_ID, HOST_USER_ID));
		when(roomImageRepository.findByRoomIdInOrderBySortOrderAsc(List.of(ROOM_ID))).thenReturn(List.of());
		when(hostAccommodationQueryService.toRoomResponse(any(Room.class), any())).thenAnswer(inv -> {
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

	@Test
	@DisplayName("공개 중이 아닌(DRAFT) 숙소를 숨기면 INVALID_LISTING_STATUS_TRANSITION이고 이력을 남기지 않는다")
	void hide_draftAccommodation() {
		givenAccommodation(accommodation(BUSINESS_ID, false));

		assertError(AccommodationErrorCode.INVALID_LISTING_STATUS_TRANSITION,
				() -> service.hide(HOST_USER_ID, ACCOMMODATION_ID));
		verify(statusHistoryRepository, never()).save(any());
	}

	@Test
	@DisplayName("판매 중 객실이나 환불정책이 없으면 검수 요청은 NOT_READY_TO_LIST이고 상태가 그대로다")
	void requestReview_notReadyToList() {
		Accommodation accommodation = accommodation(BUSINESS_ID, false);
		givenAccommodation(accommodation);
		when(roomRepository.existsByAccommodationIdAndStatus(ACCOMMODATION_ID, RoomStatus.ACTIVE)).thenReturn(false);

		assertError(AccommodationErrorCode.NOT_READY_TO_LIST,
				() -> service.requestReview(HOST_USER_ID, ACCOMMODATION_ID));
		assertEquals(Accommodation.ListingStatus.DRAFT, accommodation.getListingStatus());
	}

	// ===== 숙소 수정 =====

	@Test
	@DisplayName("없는 숙소를 수정하면 ACCOMMODATION_NOT_FOUND")
	void update_accommodationNotFound() {
		when(accommodationRepository.findById(ACCOMMODATION_ID)).thenReturn(Optional.empty());

		assertError(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND,
				() -> service.update(HOST_USER_ID, ACCOMMODATION_ID, updateRequest(null, null, null)));
	}

	@Test
	@DisplayName("없는 지역으로 수정하면 REGION_NOT_FOUND")
	void update_regionNotFound() {
		givenOwnedAccommodation();
		when(regionRepository.existsById(99L)).thenReturn(false);

		assertError(AccommodationErrorCode.REGION_NOT_FOUND,
				() -> service.update(HOST_USER_ID, ACCOMMODATION_ID, updateRequest(99L, null, null)));
	}

	@Test
	@DisplayName("없는 카테고리로 수정하면 CATEGORY_NOT_FOUND")
	void update_categoryNotFound() {
		givenOwnedAccommodation();
		when(categoryRepository.existsById(99L)).thenReturn(false);

		assertError(AccommodationErrorCode.CATEGORY_NOT_FOUND,
				() -> service.update(HOST_USER_ID, ACCOMMODATION_ID, updateRequest(null, 99L, null)));
	}

	@Test
	@DisplayName("없는 편의시설이 섞여 있으면 AMENITY_NOT_FOUND이고 편의시설을 저장하지 않는다")
	void update_amenityNotFound() {
		givenOwnedAccommodation();
		when(amenityRepository.findAllById(any())).thenReturn(List.of(mock(Amenity.class)));

		assertError(AccommodationErrorCode.AMENITY_NOT_FOUND,
				() -> service.update(HOST_USER_ID, ACCOMMODATION_ID, updateRequest(null, null, List.of(1L, 99L))));
		verify(accommodationAmenityRepository, never()).save(any());
	}

	// ===== 객실 추가 =====

	@Test
	@DisplayName("최대 인원이 기준 인원보다 적으면 INVALID_CAPACITY이고 객실을 저장하지 않는다")
	void addRoom_invalidCapacity() {
		givenOwnedAccommodation();

		assertError(AccommodationErrorCode.INVALID_CAPACITY, () -> service.addRoom(HOST_USER_ID, ACCOMMODATION_ID,
				new RoomCreateRequest("디럭스", 4, 2, BigDecimal.ZERO, BigDecimal.TEN, null)));
		verify(roomRepository, never()).save(any());
	}

	// ===== 환불정책 =====

	@Test
	@DisplayName("같은 일수의 환불 규칙이 두 개면 DUPLICATE_REFUND_RULE이고 정책을 저장하지 않는다")
	void putRefundPolicy_duplicateRule() {
		givenAccommodation(accommodation(BUSINESS_ID, true));
		RefundPolicyRequest request = new RefundPolicyRequest("환불 규정", List.of(
				new RefundRule(3, new BigDecimal("0.5")), new RefundRule(3, BigDecimal.ONE)));

		assertError(AccommodationErrorCode.DUPLICATE_REFUND_RULE,
				() -> service.putRefundPolicy(HOST_USER_ID, ACCOMMODATION_ID, request));
		verify(refundPolicyRepository, never()).save(any());
	}

	// ===== 테스트용 데이터 만들기 =====

	private static void assertError(AccommodationErrorCode expected, Executable action) {
		BusinessException e = assertThrows(BusinessException.class, action);
		assertEquals(expected, e.getErrorCode());
	}

	/** 잠그지 않고 읽는 수정·객실 추가용. */
	private void givenOwnedAccommodation() {
		when(accommodationRepository.findById(ACCOMMODATION_ID)).thenReturn(Optional.of(accommodation(BUSINESS_ID, false)));
	}

	private static AccommodationUpdateRequest updateRequest(Long regionId, Long categoryId, List<Long> amenityIds) {
		return new AccommodationUpdateRequest(regionId, categoryId, null, null, null, null, null, null, null,
				null, amenityIds);
	}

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
