package com.preen.preen_backend.accommodation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.common.storage.StorageClient;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.host.dto.HostDtos.BusinessInfo;
import com.preen.preen_backend.host.exception.HostErrorCode;
import com.preen.preen_backend.host.service.HostService;

/**
 * 숙소 주인 확인·호스트 객실 ID 목록(AccommodationOwnerQueryService) 단위 테스트.
 */
class AccommodationOwnerQueryServiceTest {

	private static final Long HOST_USER_ID = 7L;
	private static final Long BUSINESS_ID = 100L;
	private static final Long ACCOMMODATION_ID = 10L;

	@Mock private AccommodationRepository accommodationRepository;
	@Mock private RoomRepository roomRepository;
	@Mock private HostService hostService;

	// 사진 key → URL 변환. 테스트에서는 받은 값을 그대로 돌려준다.
	@Mock private StorageClient storageClient;

	@InjectMocks private AccommodationOwnerQueryService service;

	@BeforeEach
	void setUp() {
		MockitoAnnotations.openMocks(this);
		when(storageClient.urlFor(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	// ===== isOwnedBy =====

	@Test
	@DisplayName("숙소 사업자가 이 회원의 사업자면 주인이다")
	void isOwnedBy_owner() {
		when(hostService.findBusinessIdOf(HOST_USER_ID)).thenReturn(Optional.of(BUSINESS_ID));
		when(accommodationRepository.existsByIdAndHostBusinessId(ACCOMMODATION_ID, BUSINESS_ID)).thenReturn(true);

		assertTrue(service.isOwnedBy(ACCOMMODATION_ID, HOST_USER_ID));
	}

	@Test
	@DisplayName("다른 사업자의 숙소면 주인이 아니다")
	void isOwnedBy_otherBusiness() {
		when(hostService.findBusinessIdOf(HOST_USER_ID)).thenReturn(Optional.of(BUSINESS_ID));
		when(accommodationRepository.existsByIdAndHostBusinessId(ACCOMMODATION_ID, BUSINESS_ID)).thenReturn(false);

		assertFalse(service.isOwnedBy(ACCOMMODATION_ID, HOST_USER_ID));
	}

	@Test
	@DisplayName("사업자가 없는 일반 게스트는 예외 없이 주인이 아니다")
	void isOwnedBy_guestWithoutBusiness() {
		when(hostService.findBusinessIdOf(HOST_USER_ID)).thenReturn(Optional.empty());

		assertFalse(service.isOwnedBy(ACCOMMODATION_ID, HOST_USER_ID));
		verify(accommodationRepository, never()).existsByIdAndHostBusinessId(anyLong(), anyLong());
	}

	// ===== getRoomIdsOfHost =====

	@Test
	@DisplayName("숙소 ID가 없으면 사업자의 전체 객실 ID를 한 번에 조회한다")
	void getRoomIdsOfHost_allAccommodations() {
		when(hostService.getBusinessOf(HOST_USER_ID)).thenReturn(new BusinessInfo(BUSINESS_ID, HOST_USER_ID));
		when(roomRepository.findIdsByHostBusinessId(BUSINESS_ID)).thenReturn(List.of(1L, 2L, 3L));

		assertEquals(List.of(1L, 2L, 3L), service.getRoomIdsOfHost(HOST_USER_ID, null));
	}

	@Test
	@DisplayName("본인 숙소 ID를 주면 그 숙소의 객실 ID만 조회한다")
	void getRoomIdsOfHost_ownAccommodation() {
		when(accommodationRepository.findById(ACCOMMODATION_ID)).thenReturn(Optional.of(accommodation(BUSINESS_ID)));
		when(hostService.getBusinessOf(HOST_USER_ID)).thenReturn(new BusinessInfo(BUSINESS_ID, HOST_USER_ID));
		when(roomRepository.findIdsByAccommodationId(ACCOMMODATION_ID)).thenReturn(List.of(1L, 2L));

		assertEquals(List.of(1L, 2L), service.getRoomIdsOfHost(HOST_USER_ID, ACCOMMODATION_ID));
		verify(roomRepository, never()).findIdsByHostBusinessId(anyLong());
	}

	@Test
	@DisplayName("남의 숙소 ID를 주면 NOT_OWNER 오류이고 객실은 조회하지 않는다")
	void getRoomIdsOfHost_otherAccommodation() {
		when(accommodationRepository.findById(ACCOMMODATION_ID)).thenReturn(Optional.of(accommodation(999L)));
		when(hostService.getBusinessOf(HOST_USER_ID)).thenReturn(new BusinessInfo(BUSINESS_ID, HOST_USER_ID));

		BusinessException exception = assertThrows(BusinessException.class,
				() -> service.getRoomIdsOfHost(HOST_USER_ID, ACCOMMODATION_ID));

		assertEquals(AccommodationErrorCode.NOT_OWNER, exception.getErrorCode());
		verify(roomRepository, never()).findIdsByAccommodationId(anyLong());
	}

	@Test
	@DisplayName("사업자 정보가 없는 회원이 전체 객실을 조회하면 BUSINESS_NOT_FOUND 오류이고 객실은 조회하지 않는다")
	void getRoomIdsOfHost_withoutBusiness() {
		when(hostService.getBusinessOf(HOST_USER_ID))
				.thenThrow(new BusinessException(HostErrorCode.BUSINESS_NOT_FOUND));

		BusinessException exception = assertThrows(BusinessException.class,
				() -> service.getRoomIdsOfHost(HOST_USER_ID, null));

		assertEquals(HostErrorCode.BUSINESS_NOT_FOUND, exception.getErrorCode());
		verify(roomRepository, never()).findIdsByHostBusinessId(anyLong());
	}

	// ===== 테스트용 데이터 만들기 =====

	private static Accommodation accommodation(Long hostBusinessId) {
		Accommodation accommodation = Accommodation.create(hostBusinessId, 1L, 1L, "숙소", null, "주소", null, null,
				LocalTime.of(15, 0), LocalTime.of(11, 0), LocalDateTime.of(2026, 11, 1, 0, 0));
		ReflectionTestUtils.setField(accommodation, "id", ACCOMMODATION_ID);
		return accommodation;
	}
}
