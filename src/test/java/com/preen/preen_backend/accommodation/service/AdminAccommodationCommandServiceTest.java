package com.preen.preen_backend.accommodation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.ListingStatusResponse;
import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.entity.AccommodationStatusHistory;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationStatusHistoryRepository;
import com.preen.preen_backend.common.exception.BusinessException;

/**
 * 관리자 숙소 검수·정지(AdminAccommodationCommandService) 단위 테스트.
 * 상태를 바꿀 때마다 처리한 관리자, 바뀌기 전·후 상태, 사유가 이력에 남는지 확인합니다.
 */
class AdminAccommodationCommandServiceTest {

	private static final Long ADMIN_USER_ID = 1L;
	private static final Long ACCOMMODATION_ID = 10L;

	@Mock private AccommodationRepository accommodationRepository;
	@Mock private AccommodationStatusHistoryRepository statusHistoryRepository;

	@InjectMocks private AdminAccommodationCommandService service;

	@BeforeEach
	void setUp() {
		MockitoAnnotations.openMocks(this);
	}

	@Test
	@DisplayName("반려하면 REJECTED가 되고, 관리자와 앞뒤 공백을 지운 사유를 이력에 남긴다")
	void rejectRecordsReason() {
		givenAccommodation(ListingStatus.PENDING);

		ListingStatusResponse response = service.reject(ADMIN_USER_ID, ACCOMMODATION_ID, "  사진이 실제 숙소와 다릅니다. ");

		assertEquals(ListingStatus.REJECTED, response.listingStatus());
		AccommodationStatusHistory history = savedHistory();
		assertEquals(ACCOMMODATION_ID, history.getAccommodationId());
		assertEquals(ADMIN_USER_ID, history.getChangedBy());
		assertEquals(ListingStatus.PENDING, history.getPreviousStatus());
		assertEquals(ListingStatus.REJECTED, history.getNewStatus());
		assertEquals("사진이 실제 숙소와 다릅니다.", history.getReason());
	}

	@Test
	@DisplayName("정지하면 SUSPENDED가 되고 사유를 이력에 남긴다")
	void suspendRecordsReason() {
		givenAccommodation(ListingStatus.LISTED);

		service.suspend(ADMIN_USER_ID, ACCOMMODATION_ID, "허위 정보 신고");

		AccommodationStatusHistory history = savedHistory();
		assertEquals(ListingStatus.LISTED, history.getPreviousStatus());
		assertEquals(ListingStatus.SUSPENDED, history.getNewStatus());
		assertEquals("허위 정보 신고", history.getReason());
	}

	@Test
	@DisplayName("승인은 사유 없이 PENDING → LISTED 이력을 남긴다")
	void approveRecordsHistoryWithoutReason() {
		givenAccommodation(ListingStatus.PENDING);

		service.approve(ADMIN_USER_ID, ACCOMMODATION_ID);

		AccommodationStatusHistory history = savedHistory();
		assertEquals(ListingStatus.LISTED, history.getNewStatus());
		assertNull(history.getReason());
	}

	@Test
	@DisplayName("바꿀 수 없는 상태면 오류가 나고 이력을 남기지 않는다")
	void invalidTransitionSavesNothing() {
		givenAccommodation(ListingStatus.LISTED);

		assertThrows(BusinessException.class, () -> service.reject(ADMIN_USER_ID, ACCOMMODATION_ID, "사유"));

		verify(statusHistoryRepository, never()).save(any());
	}

	@Test
	@DisplayName("없는 숙소면 ACCOMMODATION_NOT_FOUND")
	void notFound() {
		when(accommodationRepository.findByIdForUpdate(ACCOMMODATION_ID)).thenReturn(Optional.empty());

		BusinessException e = assertThrows(BusinessException.class,
				() -> service.approve(ADMIN_USER_ID, ACCOMMODATION_ID));

		assertEquals(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND, e.getErrorCode());
		verify(statusHistoryRepository, never()).save(any());
	}

	// ===== 테스트용 데이터 만들기 =====

	private void givenAccommodation(ListingStatus status) {
		Accommodation accommodation = Accommodation.create(100L, 1L, 1L, "숙소", null, "주소", null, null,
				LocalTime.of(15, 0), LocalTime.of(11, 0), LocalDateTime.of(2026, 12, 1, 0, 0));
		ReflectionTestUtils.setField(accommodation, "id", ACCOMMODATION_ID);
		ReflectionTestUtils.setField(accommodation, "listingStatus", status);
		when(accommodationRepository.findByIdForUpdate(ACCOMMODATION_ID)).thenReturn(Optional.of(accommodation));
	}

	private AccommodationStatusHistory savedHistory() {
		ArgumentCaptor<AccommodationStatusHistory> captor = ArgumentCaptor.forClass(AccommodationStatusHistory.class);
		verify(statusHistoryRepository).save(captor.capture());
		return captor.getValue();
	}
}
