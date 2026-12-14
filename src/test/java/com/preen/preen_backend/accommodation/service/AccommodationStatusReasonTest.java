package com.preen.preen_backend.accommodation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.LocalTime;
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
import com.preen.preen_backend.common.storage.StorageClient;
import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.entity.AccommodationStatusHistory;
import com.preen.preen_backend.accommodation.repository.AccommodationAmenityRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationImageRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationStatusHistoryRepository;
import com.preen.preen_backend.accommodation.repository.AmenityRepository;
import com.preen.preen_backend.accommodation.repository.CategoryRepository;
import com.preen.preen_backend.accommodation.repository.RefundPolicyRepository;
import com.preen.preen_backend.accommodation.repository.RegionRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;

/**
 * 숙소 상세(HostAccommodationQueryService.toHostDetail)의 반려·정지 사유 단위 테스트.
 * 반려·정지 상태일 때만 상태 변경 이력에서 가장 최근 사유를 읽는지 확인합니다.
 */
class AccommodationStatusReasonTest {

	private static final Long ACCOMMODATION_ID = 10L;

	@Mock private AccommodationStatusHistoryRepository statusHistoryRepository;
	// 상세를 만들 때 함께 조회하는 Repository들. 빈 결과를 돌려준다.
	@Mock private AccommodationImageRepository accommodationImageRepository;
	@Mock private AccommodationAmenityRepository accommodationAmenityRepository;
	@Mock private AmenityRepository amenityRepository;
	@Mock private RoomRepository roomRepository;
	@Mock private RegionRepository regionRepository;
	@Mock private CategoryRepository categoryRepository;
	@Mock private RefundPolicyRepository refundPolicyRepository;
	@Mock private RefundPolicyQueryService refundPolicyQueryService;

	@InjectMocks private HostAccommodationQueryService service;
	// 사진 key → URL 변환. 테스트에서는 받은 값을 그대로 돌려준다.
	@Mock private StorageClient storageClient;


	@BeforeEach
	void setUp() {
		MockitoAnnotations.openMocks(this);
		when(storageClient.urlFor(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	@DisplayName("반려된 숙소는 가장 최근 반려 사유를 statusReason으로 준다")
	void rejectedHasReason() {
		Accommodation accommodation = accommodation(ListingStatus.REJECTED);
		when(statusHistoryRepository.findFirstByAccommodationIdAndNewStatusOrderByIdDesc(
				ACCOMMODATION_ID, ListingStatus.REJECTED))
				.thenReturn(Optional.of(AccommodationStatusHistory.of(ACCOMMODATION_ID, 1L,
						ListingStatus.PENDING, ListingStatus.REJECTED, "사진이 실제 숙소와 다릅니다.")));

		HostAccommodationDetail detail = service.toHostDetail(accommodation, false);

		assertEquals("사진이 실제 숙소와 다릅니다.", detail.statusReason());
	}

	@Test
	@DisplayName("반려·정지가 아닌 숙소는 이력을 조회하지 않고 statusReason이 null이다")
	void listedHasNoReason() {
		HostAccommodationDetail detail = service.toHostDetail(accommodation(ListingStatus.LISTED), false);

		assertNull(detail.statusReason());
		verify(statusHistoryRepository, never()).findFirstByAccommodationIdAndNewStatusOrderByIdDesc(any(), eq(ListingStatus.LISTED));
	}

	@Test
	@DisplayName("정지됐는데 이력이 없으면(이력 테이블 전에 정지된 숙소) statusReason은 null이다")
	void suspendedWithoutHistory() {
		HostAccommodationDetail detail = service.toHostDetail(accommodation(ListingStatus.SUSPENDED), false);

		assertNull(detail.statusReason());
	}

	private static Accommodation accommodation(ListingStatus status) {
		Accommodation accommodation = Accommodation.create(100L, 1L, 1L, "숙소", null, "주소", null, null,
				LocalTime.of(15, 0), LocalTime.of(11, 0), LocalDateTime.of(2026, 12, 1, 0, 0));
		ReflectionTestUtils.setField(accommodation, "id", ACCOMMODATION_ID);
		ReflectionTestUtils.setField(accommodation, "listingStatus", status);
		return accommodation;
	}
}
