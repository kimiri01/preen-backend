package com.preen.preen_backend.accommodation.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.Comparator;
import java.util.Set;
import com.preen.preen_backend.accommodation.entity.*;
import com.preen.preen_backend.accommodation.dto.*;
import com.preen.preen_backend.accommodation.dto.RefundDtos.*;
import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.accommodation.repository.*;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.host.service.HostService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.entity.AccommodationCategory;
import com.preen.preen_backend.accommodation.entity.AccommodationImage;
import com.preen.preen_backend.accommodation.entity.Region;
import com.preen.preen_backend.accommodation.dto.AccommodationSummaryResponse;
import com.preen.preen_backend.accommodation.dto.CategoryResponse;
import com.preen.preen_backend.accommodation.dto.RegionResponse;
import com.preen.preen_backend.accommodation.repository.AccommodationImageRepository;
import com.preen.preen_backend.accommodation.repository.AccommodationRepository;
import com.preen.preen_backend.accommodation.repository.CategoryRepository;
import com.preen.preen_backend.accommodation.repository.RegionRepository;
import com.preen.preen_backend.accommodation.repository.RoomPriceRepository;
import com.preen.preen_backend.common.response.PageResponse;
import com.preen.preen_backend.common.storage.StorageClient;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.*;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.AmenityResponse;
import lombok.RequiredArgsConstructor;

/** 카테고리·지역·편의시설과 공개 숙소 검색 "조회" 전용 서비스 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccommodationQueryService {

	private static final int MAX_PAGE_SIZE = 50;
	private static final int MAX_KEYWORD_LENGTH = 100;
	/**
	 * 시·도 단계 지역 (domain2 Region.level)
	 */
	private static final int LEVEL_PROVINCE = 1;

	private final CategoryRepository categoryRepository;
	private final RegionRepository regionRepository;
	private final AccommodationRepository accommodationRepository;
	private final AccommodationImageRepository accommodationImageRepository;
	private final AccommodationAmenityRepository accommodationAmenityRepository;
	/** DB의 사진 key를 화면용 URL로 바꾼다 (S3면 Presigned URL). */
	private final StorageClient storageClient;
	private final RoomRepository roomRepository;
	private final RoomImageRepository roomImageRepository;
	private final AmenityRepository amenityRepository;
	private final RefundPolicyRepository refundPolicyRepository;
	private final RefundPolicyRuleRepository refundPolicyRuleRepository;
	private final RoomPriceRepository roomPriceRepository;
	private final HostService hostService;
	private final HostAccountRepository hostAccountRepository;
	private final AccommodationStatusHistoryRepository accommodationStatusHistoryRepository;

	public List<CategoryResponse> getCategories() {
		return categoryRepository.findAllByOrderBySortOrderAsc().stream()
				.map(CategoryResponse::from)
				.toList();
	}

	public List<RegionResponse> getRegions() {
		return regionRepository.findAllByLevelOrderByIdAsc(LEVEL_PROVINCE).stream()
				.map(RegionResponse::from)
				.toList();
	}

	/** 편의시설 목록을 등록 순서(id)대로 돌려준다. 호스트가 숙소를 등록·수정할 때 고르는 선택지다. */
	public List<AmenityResponse> getAmenities() {
		return amenityRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
				.map(amenity -> new AmenityResponse(amenity.getId(), amenity.getName()))
				.toList();
	}

	/**
	 * 공개(LISTED) 숙소를 최근 등록순으로 조회합니다.
	 * keyword, categoryId, regionId, guestCount는 없으면(null) 해당 조건을 적용하지 않습니다.
	 * keyword는 숙소명에 그 글자가 들어 있는 숙소만 찾습니다. (대소문자 구분 없음, 공백뿐이면 조건 없음)
	 * guestCount는 최대 인원이 그 이상인 판매 중 객실이 있는 숙소만 찾습니다.
	 */
	public PageResponse<AccommodationSummaryResponse> getAccommodations(String keyword, Long categoryId,
																		Long regionId, Integer guestCount, LocalDate checkIn, LocalDate checkOut, int page, int size) {
		if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
			throw new BusinessException(AccommodationErrorCode.SEARCH_KEYWORD_TOO_LONG);
		}
		if (guestCount != null && guestCount < 1) {
			throw new BusinessException(AccommodationErrorCode.INVALID_GUEST_COUNT);
		}
		// 잘못된 값이 와도 에러 대신 허용 범위로 보정합니다. (page 0 이상, size 1~50)
		int safePage = Math.max(page, 0);
		int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
		Pageable pageable = PageRequest.of(safePage, safeSize,
				Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));

		boolean dateFilter = checkIn != null || checkOut != null;
		if (dateFilter) {
			if (checkIn == null || checkOut == null) {
				throw new BusinessException(AccommodationErrorCode.INCOMPLETE_DATE_RANGE);
			}
			if (!checkOut.isAfter(checkIn)) {
				throw new BusinessException(AccommodationErrorCode.INVALID_DATE_RANGE);
			}
		}
		long nights = dateFilter ? ChronoUnit.DAYS.between(checkIn, checkOut) : 0;
		LocalDate from = dateFilter ? checkIn : LocalDate.EPOCH;
		LocalDate to = dateFilter ? checkOut : LocalDate.EPOCH;

		Page<Accommodation> result = accommodationRepository.search(ListingStatus.LISTED, toNamePattern(keyword),
				categoryId, regionId, guestCount, dateFilter, from, to, nights, pageable);
		return new PageResponse<>(
				toSummaries(result.getContent()),
				result.getNumber(),
				result.getSize(),
				result.getTotalElements(),
				result.getTotalPages(),
				result.hasNext());
	}

	/**
	 * 검색어를 "포함" LIKE 패턴으로 바꿉니다. 비어 있으면 null(조건 없음)입니다.
	 * 검색어 안의 %, _는 글자 그대로 찾도록 '!'로 이스케이프합니다.
	 */
	private static String toNamePattern(String keyword) {
		if (keyword == null || keyword.isBlank()) {
			return null;
		}
		String escaped = keyword.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_");
		return "%" + escaped + "%";
	}

	/**
	 * 숙소 목록에 카테고리명·지역명·대표 사진을 붙입니다.
	 * 연관관계가 없으므로 id 묶음으로 한 번씩만 조회합니다. (N+1 방지)
	 */
	List<AccommodationSummaryResponse> toSummaries(List<Accommodation> accommodations) {
		if (accommodations.isEmpty()) {
			return List.of();
		}
		Map<Long, String> categoryNames = categoryRepository.findAll().stream()
				.collect(Collectors.toMap(AccommodationCategory::getId, AccommodationCategory::getName));
		Map<Long, String> regionNames = regionRepository.findAll().stream()
				.collect(Collectors.toMap(Region::getId, Region::getName));
		List<Long> ids = accommodations.stream().map(Accommodation::getId).toList();
		Map<Long, String> thumbnails = accommodationImageRepository
				.findAllByAccommodationIdInOrderBySortOrderAsc(ids).stream()
				.collect(Collectors.toMap(AccommodationImage::getAccommodationId,
						image -> storageClient.urlFor(image.getImageUrl()), (first, later) -> first));
		// [kny] 카드의 "최저 1박 요금" = 판매 중(ACTIVE) 객실의 기본가 중 가장 낮은 값 (STAY-001)
		Map<Long, Integer> minPrices = roomPriceRepository.findMinNightlyPrices(ids).stream()
				.collect(Collectors.toMap(RoomPriceRepository.MinPrice::getAccommodationId,
						price -> price.getMinNightlyPrice().intValue()));

		Function<Accommodation, AccommodationSummaryResponse> mapper = a -> new AccommodationSummaryResponse(
				a.getId(),
				a.getName(),
				a.getAddress(),
				a.getRegionId(),
				regionNames.get(a.getRegionId()),
				a.getCategoryId(),
				categoryNames.get(a.getCategoryId()),
				thumbnails.get(a.getId()),
				minPrices.get(a.getId()));
		return accommodations.stream().map(mapper).toList();
	}


	/** 호스트의 내 숙소 목록. 공개 상태와 관계없이 모두, 최근 등록순. */

	public List<HostAccommodationSummary> getHostSummaries(Long hostBusinessId) {
		List<Accommodation> accommodations =
				accommodationRepository.findByHostBusinessIdOrderByIdDesc(hostBusinessId);
		if (accommodations.isEmpty()) {
			return List.of();
		}

		List<Long> ids = accommodations.stream().map(Accommodation::getId).toList();
		Map<Long, AccommodationSummaryResponse> summaries = toSummaries(accommodations).stream()
				.collect(Collectors.toMap(AccommodationSummaryResponse::id, Function.identity()));
		Map<Long, List<Room>> roomsByAccommodation = roomRepository.findByAccommodationIdIn(ids).stream()
				.collect(Collectors.groupingBy(Room::getAccommodationId));
		Set<Long> withPolicy = refundPolicyRepository.findByAccommodationIdInAndActiveTrue(ids).stream()
				.map(RefundPolicy::getAccommodationId)
				.collect(Collectors.toSet());

		return accommodations.stream()
				.map(a -> toHostSummary(
						a,
						summaries.get(a.getId()),
						roomsByAccommodation.getOrDefault(a.getId(), List.of()),
						withPolicy.contains(a.getId())))
				.toList();
	}

	private HostAccommodationSummary toHostSummary(Accommodation a, AccommodationSummaryResponse r,
												   List<Room> rooms, boolean hasPolicy) {
		int activeRooms = (int) rooms.stream().filter(Room::isActive).count();
		boolean publishable = activeRooms > 0 && hasPolicy;

		return new HostAccommodationSummary(
				a.getId(), a.getName(), a.getAddress(),
				a.getRegionId(), r.regionName(),
				a.getCategoryId(), r.categoryName(),
				r.thumbnailUrl(), a.getListingStatus(),
				rooms.size(), activeRooms, hasPolicy, publishable);
	}



	public HostAccommodationDetail toHostDetail(Accommodation accommodation, boolean activeRoomsOnly) {
		Long id = accommodation.getId();
		List<String> imageUrls = accommodationImageRepository.findByAccommodationIdOrderBySortOrderAsc(id)
				.stream()
				.map(image -> storageClient.urlFor(image.getImageUrl()))
				.toList();

		List<Long> amenityIds = accommodationAmenityRepository.findByAccommodationId(id)
				.stream()
				.map(AccommodationAmenity::getAmenityId).toList();
		List<AmenityResponse> amenities = amenityRepository.findAllById(amenityIds)
				.stream()
				.sorted(Comparator.comparing(Amenity::getId))
				.map(a -> new AmenityResponse(a.getId(), a.getName()))
				.toList();
		List<Room> rooms = roomRepository.findByAccommodationIdOrderByIdAsc(id)
				.stream()
				.filter(r -> !activeRoomsOnly || r.isActive() )
				.toList();

		Map<Long, List<String>> roomImages = rooms.isEmpty() ? Map.of()
				: roomImageRepository.findByRoomIdInOrderBySortOrderAsc(
						rooms.stream().map(Room::getId).toList())
				.stream()
				.collect(Collectors.groupingBy(RoomImage::getRoomId,
						Collectors.mapping(RoomImage::getImageUrl, Collectors.toList())));
		return new HostAccommodationDetail(

				id, accommodation.getName(), accommodation.getDescription(), accommodation.getAddress(),
				accommodation.getRegionId(),
				regionRepository.findById(accommodation.getRegionId()).map(Region::getName).orElse(null),
				accommodation.getCategoryId(),
				categoryRepository.findById(accommodation.getCategoryId()).map(AccommodationCategory::getName)
						.orElse(null),
				accommodation.getLatitude(), accommodation.getLongitude(),
				accommodation.getCheckInTime(), accommodation.getCheckOutTime(),
				accommodation.getListingStatus(), findStatusReason(accommodation), imageUrls, amenities,
				rooms.stream().map(r -> toRoomResponse(r, roomImages.getOrDefault(r.getId(), List.of()))).toList(),
				getActiveRefundPolicy(id).orElse(null));

	}

	/** 반려·정지된 숙소면 관리자가 남긴 가장 최근 사유를, 그 밖의 상태면 null을 돌려준다. */
	private String findStatusReason(Accommodation accommodation) {
		ListingStatus status = accommodation.getListingStatus();
		boolean hasAdminReason = status == ListingStatus.REJECTED || status == ListingStatus.SUSPENDED;
		if (!hasAdminReason) {
			return null;
		}
		return accommodationStatusHistoryRepository
				.findFirstByAccommodationIdAndNewStatusOrderByIdDesc(accommodation.getId(), status)
				.map(AccommodationStatusHistory::getReason)
				.orElse(null);
	}


	public RoomResponse toRoomResponse(Room room, List<String> imageUrls) {
		List<String> urls = imageUrls.stream().map(storageClient::urlFor).toList();
		return new RoomResponse(room.getId(), room.getName(), room.getCapacity(), room.getMaxCapacity(),
				room.getExtraPersonFee(), room.getNightlyPrice(), room.getStatus(), urls);
	}




//=========================================
// ---------- 다른 feature용 ----------

	public RoomInfo getRoomInfo(Long roomId) {
		Room room = roomRepository.findById(roomId)
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ROOM_NOT_FOUND));

		Accommodation accommodation = accommodationRepository.findById(room.getAccommodationId())
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND));

		return toRoomInfo(room, accommodation);
	}

	/**여러 객실의 정보를 한 번에 조회한다(예약 목록용). 객실, 숙소가 없으면 결과에서 빠진다.*/
	public Map<Long, RoomInfo> getRoomInfos(Collection<Long> roomIds){
		if(roomIds.isEmpty()){
			return Map.of();
		}
		List<Room> rooms = roomRepository.findAllById(roomIds);
		Map<Long, Accommodation> accommodations = accommodationRepository
				.findAllById(rooms.stream().map(Room::getAccommodationId).distinct().toList())
				.stream()
				.collect(Collectors.toMap(Accommodation::getId, Function.identity()));

		return rooms.stream()
				.filter(room->accommodations.containsKey(room.getAccommodationId()))
				.collect(Collectors.toMap(Room::getId,
						room -> toRoomInfo(room, accommodations.get(room.getAccommodationId()))));
	}

	/** 숙소별 대표 사진 (sort_order 첫 번째). 사진이 없는 숙소는 결과에 없다. */
	public Map<Long, String> getMainImageUrls(Collection<Long> accommodationIds){
		if(accommodationIds.isEmpty()){
			return Map.of();
		}
		return accommodationImageRepository.findAllByAccommodationIdInOrderBySortOrderAsc(accommodationIds)
				.stream()
				.collect(Collectors.toMap(AccommodationImage::getAccommodationId,
						image -> storageClient.urlFor(image.getImageUrl()), (first, next) -> first));
	}

	/** 공개(LISTED) 숙소의 판매 중(ACTIVE) 객실을 id 순으로 돌려준다. 없거나 공개되지 않은 숙소면 ACCOMMODATION_NOT_FOUND(상세 조회와 같은 404). */
	public List<RoomInfo> getActiveRoomsOfListedAccommodation(Long accommodationId) {
		Accommodation accommodation = accommodationRepository.findById(accommodationId)
				.filter(Accommodation::isListed)
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND));
		return roomRepository.findByAccommodationIdOrderByIdAsc(accommodationId).stream()
				.filter(Room::isActive)
				.map(room -> toRoomInfo(room, accommodation))
				.toList();
	}

	/** 객실별 대표 사진 (sort_order 첫 번째). 사진이 없는 객실은 결과에 없다. */
	public Map<Long, String> getRoomMainImageUrls(Collection<Long> roomIds) {
		if (roomIds.isEmpty()) {
			return Map.of();
		}
		return roomImageRepository.findByRoomIdInOrderBySortOrderAsc(roomIds).stream()
				.collect(Collectors.toMap(RoomImage::getRoomId,
						image -> storageClient.urlFor(image.getImageUrl()), (first, next) -> first));
	}



	/** 이 회원이 숙소 주인(숙소 사업자의 호스트)인지 */
	public boolean isOwnedBy(Long accommodationId, Long userId) {
		return hostService.findBusinessIdOf(userId)
				.map(businessId -> accommodationRepository.existsByIdAndHostBusinessId(accommodationId, businessId))
				.orElse(false); // 사업자가 없는 일반 게스트 → 주인 아님
	}


	private RoomInfo toRoomInfo(Room room, Accommodation accommodation) {
		return new RoomInfo(room.getId(), accommodation.getId(), accommodation.getName(), room.getName(),
				room.getCapacity(), room.getMaxCapacity(), room.getExtraPersonFee(), room.getNightlyPrice(),
				room.isActive() && accommodation.isListed());
	}



	/** 현재 적용 중인 환불정책과 규칙 (일수 내림차순). */
	public Optional<RefundPolicyResponse> getActiveRefundPolicy(Long accommodationId) {
		return refundPolicyRepository.findFirstByAccommodationIdAndActiveTrueOrderByIdDesc(accommodationId)
				.map(this::toPolicyResponse);
	}


	public RefundPolicyResponse toPolicyResponse(RefundPolicy policy) {
		List<RefundRule> rules = refundPolicyRuleRepository
				.findByRefundPolicyIdOrderByDaysBeforeDesc(policy.getId()).stream()
				.map(r -> new RefundRule(r.getDaysBefore(), r.getRefundRate()))
				.toList();
		return new RefundPolicyResponse(policy.getId(), policy.getVersion(), policy.getPolicyText(), rules);
	}



	/** 객실이 그 회원(호스트)의 것인지 검사한다. 아니면 예외. */
	public void assertRoomOwner(Long roomId, Long userId) {
		Room room = roomRepository.findById(roomId)
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ROOM_NOT_FOUND));
		assertAccommodationOwner(room.getAccommodationId(), userId);
	}

	public void assertAccommodationOwner(Long accommodationId, Long userId) {
		Accommodation accommodation = accommodationRepository.findById(accommodationId)
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND));

		Long myBusinessId = hostService.getBusinessOf(userId).businessId();
		boolean isOwner = myBusinessId.equals(accommodation.getHostBusinessId());
		if (!isOwner) {
			throw new BusinessException(AccommodationErrorCode.NOT_OWNER);
		}
	}


	/** 판매 중(ACTIVE)인 모든 객실. 재고 자동 생성 스케줄러가 쓴다. */
	public List<RoomInfo> getAllActiveRooms() {
		List<Room> rooms = roomRepository.findByStatus(Room.RoomStatus.ACTIVE);
		Map<Long, Accommodation> accommodations = accommodationRepository
				.findAllById(rooms.stream().map(Room::getAccommodationId).distinct().toList()).stream()
				.collect(Collectors.toMap(Accommodation::getId, Function.identity()));
		return rooms.stream()
				.filter(r -> accommodations.containsKey(r.getAccommodationId()))
				.map(r -> toRoomInfo(r, accommodations.get(r.getAccommodationId())))
				.toList();
	}

	/**
	 * 호스트의 객실 ID 목록. accommodationId를 주면 그 숙소의 객실만 돌려주고, 본인 숙소가 아니면 예외.
	 */
	public List<Long> getRoomIdsOfHost(Long userId, Long accommodationId) {
		// accommodationId를 주면 그 숙소의 객실만 돌려준다.
		if (accommodationId != null) {
			assertAccommodationOwner(accommodationId, userId);
			return roomRepository.findIdsByAccommodationId(accommodationId);
		}

		// accommodationId가 없으면 호스트의 전체 숙소의 객실을 돌려준다.
		Long businessId = hostService.getBusinessOf(userId).businessId();
		return roomRepository.findIdsByHostBusinessId(businessId);
	}

}
