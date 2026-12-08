package com.preen.preen_backend.accommodation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.entity.AccommodationCategory;
import com.preen.preen_backend.accommodation.entity.AccommodationStatusHistory;
import com.preen.preen_backend.accommodation.entity.RefundPolicy;
import com.preen.preen_backend.accommodation.entity.Region;
import com.preen.preen_backend.accommodation.entity.Room;
import com.preen.preen_backend.accommodation.dto.AccommodationStatusHistoryResponse;
import com.preen.preen_backend.accommodation.dto.AccommodationStatusHistoryResponse.ChangedByType;
import com.preen.preen_backend.accommodation.dto.AdminAccommodationDetailResponse;
import com.preen.preen_backend.accommodation.dto.AdminAccommodationSummaryResponse;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.HostAccommodationDetail;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationStatusHistoryRepository;
import com.preen.preen_backend.accommodation.repository.CategoryRepository;
import com.preen.preen_backend.accommodation.repository.HostAccountRepository;
import com.preen.preen_backend.accommodation.repository.HostAccountRepository.BusinessNameView;
import com.preen.preen_backend.accommodation.repository.HostAccountRepository.BusinessView;
import com.preen.preen_backend.accommodation.repository.RefundPolicyRepository;
import com.preen.preen_backend.accommodation.repository.RegionRepository;
import com.preen.preen_backend.accommodation.repository.RoomRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;

/** 관리자 숙소 검수 목록(AdminAccommodationQueryService) 단위 테스트 */
class AdminAccommodationQueryServiceTest {

	private static final AuthenticatedUser ADMIN = new AuthenticatedUser(1L, UserRole.ADMIN, "s1");
	private static final AuthenticatedUser HOST = new AuthenticatedUser(2L, UserRole.HOST, "s2");

	private final AccommodationRepository accommodationRepository = mock(AccommodationRepository.class);
	private final HostAccountRepository hostAccountRepository = mock(HostAccountRepository.class);
	private final RegionRepository regionRepository = mock(RegionRepository.class);
	private final CategoryRepository categoryRepository = mock(CategoryRepository.class);
	private final RoomRepository roomRepository = mock(RoomRepository.class);
	private final RefundPolicyRepository refundPolicyRepository = mock(RefundPolicyRepository.class);
	private final HostAccommodationQueryService hostAccommodationQueryService = mock(HostAccommodationQueryService.class);
	private final AccommodationStatusHistoryRepository statusHistoryRepository =
			mock(AccommodationStatusHistoryRepository.class);

	private AdminAccommodationQueryService service;

	@BeforeEach
	void setUp() {
		service = new AdminAccommodationQueryService(accommodationRepository, hostAccountRepository,
				regionRepository, categoryRepository, roomRepository, refundPolicyRepository,
				hostAccommodationQueryService, statusHistoryRepository);
	}

	@Test
	@DisplayName("ADMIN이 아니면 ADMIN_ONLY 오류를 던지고 DB를 조회하지 않는다")
	void rejectsNonAdmin() {
		BusinessException exception = assertThrows(BusinessException.class,
				() -> service.getAccommodations(HOST, ListingStatus.PENDING, 0, 20));

		assertEquals(AccommodationErrorCode.ADMIN_ONLY, exception.getErrorCode());
		verifyNoInteractions(accommodationRepository);
	}

	@Test
	@DisplayName("숙소마다 사업자명·지역·카테고리·객실 수·환불 정책 여부를 채워 반환한다")
	void returnsSummaries() {
		Accommodation first = accommodation(10L, 100L);
		Accommodation second = accommodation(11L, 100L);
		when(accommodationRepository.findByListingStatus(eq(ListingStatus.PENDING), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of(first, second)));
		when(hostAccountRepository.findBusinessNames(anyCollection()))
				.thenReturn(List.of(businessName(100L, "프린 사업자")));
		when(regionRepository.findAllById(anyCollection())).thenReturn(List.of(withId(Region.of(null, "서울", 1), 1L)));
		when(categoryRepository.findAllById(anyCollection()))
				.thenReturn(List.of(withId(AccommodationCategory.of("호텔", 1), 2L)));
		when(roomRepository.findByAccommodationIdIn(anyCollection())).thenReturn(List.of(room(10L), room(10L)));
		when(refundPolicyRepository.findByAccommodationIdInAndActiveTrue(anyCollection()))
				.thenReturn(List.of(RefundPolicy.createActive(10L, "v1", "정책")));

		PageResponse<AdminAccommodationSummaryResponse> result =
				service.getAccommodations(ADMIN, ListingStatus.PENDING, 0, 20);

		AdminAccommodationSummaryResponse withRooms = result.content().get(0);
		assertEquals(10L, withRooms.id());
		assertEquals("프린 사업자", withRooms.businessName());
		assertEquals("서울", withRooms.regionName());
		assertEquals("호텔", withRooms.categoryName());
		assertEquals(ListingStatus.PENDING, withRooms.listingStatus());
		assertEquals(2L, withRooms.roomCount());
		assertTrue(withRooms.hasRefundPolicy());

		AdminAccommodationSummaryResponse empty = result.content().get(1);
		assertEquals(0L, empty.roomCount());
		assertFalse(empty.hasRefundPolicy());
	}

	@Test
	@DisplayName("결과가 없으면 사업자명 등을 조회하지 않고, 페이지 크기는 50으로 제한한다")
	void emptyPageSkipsLookups() {
		when(accommodationRepository.findByListingStatus(eq(ListingStatus.SUSPENDED), any(Pageable.class)))
				.thenReturn(Page.empty());

		PageResponse<AdminAccommodationSummaryResponse> result =
				service.getAccommodations(ADMIN, ListingStatus.SUSPENDED, -1, 500);

		assertTrue(result.content().isEmpty());
		ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
		verify(accommodationRepository).findByListingStatus(eq(ListingStatus.SUSPENDED), pageable.capture());
		assertEquals(0, pageable.getValue().getPageNumber());
		assertEquals(50, pageable.getValue().getPageSize());
		verifyNoInteractions(hostAccountRepository);
	}

	@Test
	@DisplayName("상세는 호스트 상세와 같은 내용에 사업자명·사업자등록번호를 더해 반환한다")
	void returnsDetailWithBusiness() {
		Accommodation accommodation = accommodation(10L, 100L);
		when(accommodationRepository.findById(10L)).thenReturn(Optional.of(accommodation));
		when(hostAccommodationQueryService.toHostDetail(accommodation, false)).thenReturn(new HostAccommodationDetail(
				10L, "숙소10", null, "주소", 1L, "서울", 2L, "호텔", null, null, LocalTime.of(15, 0),
				LocalTime.of(11, 0), ListingStatus.PENDING, null, List.of(), List.of(), List.of(), null));
		when(hostAccountRepository.findBusiness(100L)).thenReturn(Optional.of(business("프린 사업자", "1234567890")));

		AdminAccommodationDetailResponse detail = service.getDetail(ADMIN, 10L);

		assertEquals(10L, detail.id());
		assertEquals("서울", detail.regionName());
		assertEquals(ListingStatus.PENDING, detail.listingStatus());
		assertEquals("프린 사업자", detail.business().businessName());
		assertEquals("1234567890", detail.business().businessRegistrationNo());
	}

	@Test
	@DisplayName("상세: 없는 숙소면 ACCOMMODATION_NOT_FOUND, ADMIN이 아니면 ADMIN_ONLY")
	void detailErrors() {
		when(accommodationRepository.findById(99L)).thenReturn(Optional.empty());

		BusinessException notFound = assertThrows(BusinessException.class, () -> service.getDetail(ADMIN, 99L));
		BusinessException forbidden = assertThrows(BusinessException.class, () -> service.getDetail(HOST, 99L));

		assertEquals(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND, notFound.getErrorCode());
		assertEquals(AccommodationErrorCode.ADMIN_ONLY, forbidden.getErrorCode());
	}

	@Test
	@DisplayName("상태 이력은 최근 것부터 주고, 바꾼 사람이 호스트·관리자·시스템 중 누구인지 가린다")
	void returnsStatusHistoryWithChangedByType() {
		Accommodation accommodation = accommodation(10L, 100L);
		when(accommodationRepository.findById(10L)).thenReturn(Optional.of(accommodation));
		when(hostAccountRepository.findHostUserId(100L)).thenReturn(Optional.of(2L));
		AccommodationStatusHistory byAdmin = history(3L, 1L, ListingStatus.PENDING, ListingStatus.REJECTED, "사진 부족");
		AccommodationStatusHistory byHost = history(2L, 2L, ListingStatus.DRAFT, ListingStatus.PENDING, null);
		AccommodationStatusHistory bySystem = history(1L, null, null, ListingStatus.DRAFT, null);
		when(statusHistoryRepository.findByAccommodationIdOrderByIdDesc(10L))
				.thenReturn(List.of(byAdmin, byHost, bySystem));

		List<AccommodationStatusHistoryResponse> result = service.getStatusHistory(ADMIN, 10L);

		assertEquals(List.of(3L, 2L, 1L), result.stream().map(AccommodationStatusHistoryResponse::id).toList());
		assertEquals(ChangedByType.ADMIN, result.get(0).changedByType());
		assertEquals("사진 부족", result.get(0).reason());
		assertEquals(ListingStatus.PENDING, result.get(0).previousStatus());
		assertEquals(ListingStatus.REJECTED, result.get(0).newStatus());
		assertEquals(ChangedByType.HOST, result.get(1).changedByType());
		assertEquals(ChangedByType.SYSTEM, result.get(2).changedByType());
	}

	@Test
	@DisplayName("상태 이력: 없는 숙소면 ACCOMMODATION_NOT_FOUND, ADMIN이 아니면 ADMIN_ONLY")
	void statusHistoryErrors() {
		when(accommodationRepository.findById(99L)).thenReturn(Optional.empty());

		BusinessException notFound = assertThrows(BusinessException.class,
				() -> service.getStatusHistory(ADMIN, 99L));
		BusinessException forbidden = assertThrows(BusinessException.class,
				() -> service.getStatusHistory(HOST, 99L));

		assertEquals(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND, notFound.getErrorCode());
		assertEquals(AccommodationErrorCode.ADMIN_ONLY, forbidden.getErrorCode());
		verifyNoInteractions(statusHistoryRepository);
	}

	private static AccommodationStatusHistory history(Long id, Long changedBy, ListingStatus previous,
			ListingStatus next, String reason) {
		AccommodationStatusHistory history = AccommodationStatusHistory.of(10L, changedBy, previous, next, reason);
		ReflectionTestUtils.setField(history, "createdAt", Instant.parse("2026-12-01T00:00:00Z"));
		return withId(history, id);
	}

	private static BusinessView business(String name, String registrationNo) {
		return new BusinessView() {
			@Override
			public String getBusinessName() {
				return name;
			}

			@Override
			public String getBusinessRegistrationNo() {
				return registrationNo;
			}
		};
	}

	private static Accommodation accommodation(Long id, Long hostBusinessId) {
		Accommodation accommodation = Accommodation.create(hostBusinessId, 1L, 2L, "숙소" + id, null, "주소", null, null,
				LocalTime.of(15, 0), LocalTime.of(11, 0), LocalDateTime.of(2026, 12, 1, 0, 0));
		ReflectionTestUtils.setField(accommodation, "listingStatus", ListingStatus.PENDING);
		return withId(accommodation, id);
	}

	private static Room room(Long accommodationId) {
		return Room.create(accommodationId, "객실", 2, 4, BigDecimal.ZERO, BigDecimal.TEN);
	}

	private static BusinessNameView businessName(Long id, String name) {
		return new BusinessNameView() {
			@Override
			public Long getId() {
				return id;
			}

			@Override
			public String getBusinessName() {
				return name;
			}
		};
	}

	private static <T> T withId(T entity, Long id) {
		ReflectionTestUtils.setField(entity, "id", id);
		return entity;
	}
}
