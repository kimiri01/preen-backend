package com.preen.preen_backend.accommodation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.HostAccommodationDetail;
import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationAmenityRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationImageRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationStatusHistoryRepository;
import com.preen.preen_backend.accommodation.repository.AmenityRepository;
import com.preen.preen_backend.accommodation.repository.CategoryRepository;
import com.preen.preen_backend.accommodation.repository.RefundPolicyRepository;
import com.preen.preen_backend.accommodation.repository.RegionRepository;
import com.preen.preen_backend.accommodation.repository.RoomImageRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.host.dto.HostDtos.BusinessInfo;
import com.preen.preen_backend.host.service.HostService;

/** 호스트의 내 숙소 목록·상세 조회(HostAccommodationQueryService.getMine, getMyDetail) 단위 테스트 */
class HostAccommodationQueryServiceTest {

	private static final Long HOST_USER_ID = 7L;
	private static final Long BUSINESS_ID = 100L;
	private static final Long ACCOMMODATION_ID = 10L;

	@Mock private AccommodationRepository accommodationRepository;
	@Mock private HostService hostService;
	// 상세를 만들 때 함께 조회하는 Repository·Service들. 빈 결과를 돌려준다.
	@Mock private AccommodationImageRepository accommodationImageRepository;
	@Mock private AccommodationAmenityRepository accommodationAmenityRepository;
	@Mock private AmenityRepository amenityRepository;
	@Mock private RoomRepository roomRepository;
	@Mock private RoomImageRepository roomImageRepository;
	@Mock private RefundPolicyRepository refundPolicyRepository;
	@Mock private RegionRepository regionRepository;
	@Mock private CategoryRepository categoryRepository;
	@Mock private AccommodationStatusHistoryRepository accommodationStatusHistoryRepository;
	@Mock private AccommodationQueryService accommodationQueryService;
	@Mock private RefundPolicyQueryService refundPolicyQueryService;

	@InjectMocks private HostAccommodationQueryService service;

	@BeforeEach
	void setUp() {
		MockitoAnnotations.openMocks(this);
		when(hostService.getBusinessOf(HOST_USER_ID)).thenReturn(new BusinessInfo(BUSINESS_ID, HOST_USER_ID));
	}

	@Test
	@DisplayName("내 숙소 목록은 로그인한 호스트의 사업자 숙소를 조회한다")
	void getMine_usesBusinessOfLoginHost() {
		when(accommodationRepository.findByHostBusinessIdOrderByIdDesc(BUSINESS_ID)).thenReturn(List.of());

		assertTrue(service.getMine(HOST_USER_ID).isEmpty());
		verify(accommodationRepository).findByHostBusinessIdOrderByIdDesc(BUSINESS_ID);
	}

	@Test
	@DisplayName("내 숙소 상세는 공개 전(DRAFT) 숙소도 돌려준다")
	void getMyDetail_returnsOwnAccommodation() {
		when(accommodationRepository.findById(ACCOMMODATION_ID)).thenReturn(Optional.of(accommodation(BUSINESS_ID)));

		HostAccommodationDetail detail = service.getMyDetail(HOST_USER_ID, ACCOMMODATION_ID);

		assertEquals(ACCOMMODATION_ID, detail.id());
		assertEquals(Accommodation.ListingStatus.DRAFT, detail.listingStatus());
	}

	@Test
	@DisplayName("다른 호스트의 숙소 상세는 NOT_OWNER이고 객실을 조회하지 않는다")
	void getMyDetail_notOwner() {
		when(accommodationRepository.findById(ACCOMMODATION_ID)).thenReturn(Optional.of(accommodation(999L)));

		BusinessException e = assertThrows(BusinessException.class,
				() -> service.getMyDetail(HOST_USER_ID, ACCOMMODATION_ID));

		assertEquals(AccommodationErrorCode.NOT_OWNER, e.getErrorCode());
		verify(roomRepository, never()).findByAccommodationIdOrderByIdAsc(anyLong());
	}

	@Test
	@DisplayName("없는 숙소 상세는 ACCOMMODATION_NOT_FOUND이고 사업자 정보를 조회하지 않는다")
	void getMyDetail_accommodationNotFound() {
		when(accommodationRepository.findById(ACCOMMODATION_ID)).thenReturn(Optional.empty());

		BusinessException e = assertThrows(BusinessException.class,
				() -> service.getMyDetail(HOST_USER_ID, ACCOMMODATION_ID));

		assertEquals(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND, e.getErrorCode());
		verify(hostService, never()).getBusinessOf(any());
	}

	private static Accommodation accommodation(Long hostBusinessId) {
		Accommodation accommodation = Accommodation.create(hostBusinessId, 1L, 1L, "숙소", null, "주소", null, null,
				LocalTime.of(15, 0), LocalTime.of(11, 0), LocalDateTime.of(2026, 11, 1, 0, 0));
		ReflectionTestUtils.setField(accommodation, "id", ACCOMMODATION_ID);
		return accommodation;
	}
}
