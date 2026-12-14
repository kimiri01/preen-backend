package com.preen.preen_backend.accommodation.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.preen.preen_backend.common.storage.StorageClient;
import com.preen.preen_backend.accommodation.dto.AccommodationSummaryResponse;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.AmenityResponse;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.HostAccommodationDetail;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.HostAccommodationSummary;
import com.preen.preen_backend.accommodation.dto.HostAccommodationDtos.RoomResponse;
import com.preen.preen_backend.accommodation.entity.Accommodation;
import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.accommodation.entity.AccommodationAmenity;
import com.preen.preen_backend.accommodation.entity.AccommodationCategory;
import com.preen.preen_backend.accommodation.entity.AccommodationImage;
import com.preen.preen_backend.accommodation.entity.AccommodationStatusHistory;
import com.preen.preen_backend.accommodation.entity.Amenity;
import com.preen.preen_backend.accommodation.entity.RefundPolicy;
import com.preen.preen_backend.accommodation.entity.Region;
import com.preen.preen_backend.accommodation.entity.Room;
import com.preen.preen_backend.accommodation.entity.RoomImage;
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
import com.preen.preen_backend.host.service.HostService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 호스트·관리자 화면의 숙소 목록·상세 조회 (공개 상태와 관계없이 모든 숙소) */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HostAccommodationQueryService {

	private final AccommodationRepository accommodationRepository;
	private final AccommodationImageRepository accommodationImageRepository;
	private final AccommodationAmenityRepository accommodationAmenityRepository;
	private final AmenityRepository amenityRepository;
	private final RoomRepository roomRepository;
	private final RoomImageRepository roomImageRepository;
	private final RefundPolicyRepository refundPolicyRepository;
	private final RegionRepository regionRepository;
	private final CategoryRepository categoryRepository;
	private final AccommodationStatusHistoryRepository accommodationStatusHistoryRepository;
	private final AccommodationQueryService accommodationQueryService;
	private final RefundPolicyQueryService refundPolicyQueryService;
	private final HostService hostService;
    /** DB의 사진 key를 화면용 URL로 바꾼다 (S3면 Presigned URL). */
    private final StorageClient storageClient;

	/** 로그인한 호스트의 내 숙소 목록. DRAFT·LISTED·HIDDEN 모두. */
	public List<HostAccommodationSummary> getMine(Long userId) {
		return getHostSummaries(hostService.getBusinessOf(userId).businessId());
	}

	/** 로그인한 호스트의 내 숙소 상세. 공개 상태와 관계없이 조회하고, 판매 중지 객실도 포함한다. */
	public HostAccommodationDetail getMyDetail(Long userId, Long accommodationId) {
		Accommodation accommodation = accommodationRepository.findById(accommodationId)
				.orElseThrow(() -> new BusinessException(AccommodationErrorCode.ACCOMMODATION_NOT_FOUND));
		Long myBusinessId = hostService.getBusinessOf(userId).businessId();
		boolean isOwner = myBusinessId.equals(accommodation.getHostBusinessId());
		if (!isOwner) {
			throw new BusinessException(AccommodationErrorCode.NOT_OWNER);
		}
		return toHostDetail(accommodation, false);
	}

	/** 호스트의 내 숙소 목록. 공개 상태와 관계없이 모두, 최근 등록순. */
	public List<HostAccommodationSummary> getHostSummaries(Long hostBusinessId) {
		List<Accommodation> accommodations =
				accommodationRepository.findByHostBusinessIdOrderByIdDesc(hostBusinessId);
		if (accommodations.isEmpty()) {
			return List.of();
		}

		List<Long> ids = accommodations.stream().map(Accommodation::getId).toList();
		Map<Long, AccommodationSummaryResponse> summaries = accommodationQueryService.toSummaries(accommodations).stream()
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

	/** 숙소 상세(사진·편의시설·객실·환불정책·반려 사유). activeRoomsOnly면 판매 중 객실만 담는다. */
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
				refundPolicyQueryService.getActiveRefundPolicy(id).orElse(null));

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

	/** 객실을 호스트 화면용 응답으로 바꾼다. */
	public RoomResponse toRoomResponse(Room room, List<String> imageUrls) {
        List<String> urls = imageUrls.stream().map(storageClient::urlFor).toList();
		return new RoomResponse(room.getId(), room.getName(), room.getCapacity(), room.getMaxCapacity(),
				room.getExtraPersonFee(), room.getNightlyPrice(), room.getStatus(), urls);
	}
}
